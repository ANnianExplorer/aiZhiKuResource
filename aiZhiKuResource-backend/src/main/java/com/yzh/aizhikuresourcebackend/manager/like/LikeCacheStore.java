package com.yzh.aizhikuresourcebackend.manager.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 点赞读路径缓存。
 *
 * <p>本类只做 Redis 访问与 fail-open，不包含业务判断：
 * 缓存是否可信由调用方结合版本 CAS 决定；所有异常在这里吞掉并打点，
 * 保证 Redis 故障时读路径退化为 Stage 1 的直读 MySQL。
 *
 * <p>⚠️ 不使用 {@code CommonCacheManager}：它会给所有 TTL 叠加 0~300 秒
 * 随机偏移，30 秒计数快照会被拉长到 5 分钟，失去短 TTL 的意义。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
@Slf4j
public class LikeCacheStore {

    /**
     * 版本单调写穿 Lua。
     *
     * <p>ARGV[1]=新值（version|liked），ARGV[2]=新版本，ARGV[3]=TTL 秒。
     * 现有版本更大时拒绝写入，避免“旧读回填覆盖新写”。
     */
    private static final DefaultRedisScript<Long> PUT_STATE_MONOTONIC = new DefaultRedisScript<>("""
            local current = redis.call('GET', KEYS[1])
            if current then
              local sep = string.find(current, '|', 1, true)
              if sep then
                local currentVersion = tonumber(string.sub(current, 1, sep - 1))
                local incomingVersion = tonumber(ARGV[2])
                if currentVersion and incomingVersion and currentVersion > incomingVersion then
                  return 0
                end
              end
            end
            redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[3])
            return 1
            """, Long.class);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private LikeProperties properties;

    @Resource
    private LikeMetrics metrics;

    /**
     * 缓存中的关系状态。
     *
     * @param version 关系版本
     * @param liked   是否已点赞
     */
    public record CachedState(long version, boolean liked) {
    }

    /**
     * 读取关系状态。
     *
     * @param userId     用户 ID
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 命中返回值；未命中/关闭/异常返回 empty
     */
    public Optional<CachedState> getState(long userId, String targetType, long targetId) {
        if (!properties.getCache().isEnabled()) {
            return Optional.empty();
        }
        String key = LikeCacheKeys.state(targetType, targetId, userId);
        try {
            String raw = stringRedisTemplate.opsForValue().get(key);
            if (raw == null) {
                return Optional.empty();
            }
            int sep = raw.indexOf('|');
            if (sep <= 0) {
                // 脏值无法解析时主动删除，否则每次读都会踩同一个坏 key，直到 TTL 到期。
                stringRedisTemplate.delete(key);
                metrics.cache("state", "error");
                return Optional.empty();
            }
            long version = Long.parseLong(raw.substring(0, sep));
            boolean liked = "1".equals(raw.substring(sep + 1));
            return Optional.of(new CachedState(version, liked));
        } catch (Exception e) {
            metrics.cache("state", "error");
            log.debug("读取点赞状态缓存失败: key={}", key, e);
            return Optional.empty();
        }
    }

    /**
     * 写穿关系状态；旧版本不能覆盖新版本。
     *
     * @param userId     用户 ID
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param version    新版本
     * @param liked      新状态
     */
    public void putState(long userId, String targetType, long targetId, long version, boolean liked) {
        if (!properties.getCache().isEnabled()) {
            return;
        }
        LikeProperties.Cache cfg = properties.getCache();
        String key = LikeCacheKeys.state(targetType, targetId, userId);
        String value = version + "|" + (liked ? "1" : "0");
        int ttl = withJitter(cfg.getStateTtlSeconds(), cfg.getStateJitterSeconds());
        try {
            Long applied = stringRedisTemplate.execute(PUT_STATE_MONOTONIC, List.of(key),
                    value, Long.toString(version), Integer.toString(ttl));
            // Lua 返回 0 = 缓存里的版本更新，本次回填被拒绝；这不是错误，单独打点观察。
            metrics.cache("state", Long.valueOf(1L).equals(applied) ? "put" : "stale_reject");
        } catch (Exception e) {
            metrics.cache("state", "error");
            log.debug("写入点赞状态缓存失败: key={}", key, e);
        }
    }

    /**
     * 读取计数快照。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 命中返回值；未命中/关闭/异常返回 empty
     */
    public OptionalLong getCount(String targetType, long targetId) {
        if (!properties.getCache().isEnabled()) {
            return OptionalLong.empty();
        }
        String key = LikeCacheKeys.count(targetType, targetId);
        try {
            String raw = stringRedisTemplate.opsForValue().get(key);
            if (raw == null) {
                return OptionalLong.empty();
            }
            return OptionalLong.of(Long.parseLong(raw));
        } catch (Exception e) {
            // 与状态缓存同理：解析失败时删除脏值，避免持续回源失败。
            try {
                stringRedisTemplate.delete(key);
            } catch (Exception ignored) {
                // 删除失败不改变降级结果，TTL 会兜底。
            }
            metrics.cache("count", "error");
            log.debug("读取点赞计数缓存失败: key={}", key, e);
            return OptionalLong.empty();
        }
    }

    /**
     * 回填计数快照。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param count      计数
     */
    public void putCount(String targetType, long targetId, long count) {
        LikeProperties.Cache cfg = properties.getCache();
        putCount(targetType, targetId, count, cfg.getCountTtlSeconds(), cfg.getCountJitterSeconds());
    }

    /**
     * 按指定 TTL 回填计数快照；批量模式的有效计数使用更短 TTL。
     *
     * @param targetType   资源类型
     * @param targetId     资源 ID
     * @param count        计数
     * @param ttlSeconds   基础 TTL 秒
     * @param jitterSeconds 抖动秒
     */
    public void putCount(String targetType, long targetId, long count,
                         int ttlSeconds, int jitterSeconds) {
        if (!properties.getCache().isEnabled()) {
            return;
        }
        String key = LikeCacheKeys.count(targetType, targetId);
        int ttl = withJitter(ttlSeconds, jitterSeconds);
        try {
            stringRedisTemplate.opsForValue()
                    .set(key, Long.toString(count), Duration.ofSeconds(ttl));
            metrics.cache("count", "put");
        } catch (Exception e) {
            metrics.cache("count", "error");
            log.debug("写入点赞计数缓存失败: key={}", key, e);
        }
    }

    /**
     * 删除计数快照；写命令真正改变状态后调用。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     */
    public void deleteCount(String targetType, long targetId) {
        if (!properties.getCache().isEnabled()) {
            return;
        }
        try {
            stringRedisTemplate.delete(LikeCacheKeys.count(targetType, targetId));
        } catch (Exception e) {
            metrics.cache("count", "error");
            log.debug("删除点赞计数缓存失败: target={}:{}", targetType, targetId, e);
        }
    }

    /**
     * 尝试获取回源租约；抢不到说明别人正在重建，调用方直接回源但不回填。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return true=抢到租约
     */
    public boolean tryAcquireCountLease(String targetType, long targetId) {
        if (!properties.getCache().isEnabled()) {
            return false;
        }
        try {
            Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(
                    LikeCacheKeys.countLease(targetType, targetId), "1",
                    Duration.ofMillis(properties.getCache().getLeaseMillis()));
            return Boolean.TRUE.equals(acquired);
        } catch (Exception e) {
            metrics.cache("count", "error");
            log.debug("获取点赞计数回源租约失败: target={}:{}", targetType, targetId, e);
            return false;
        }
    }

    /**
     * 计算带随机抖动的 TTL，避免同批 key 在同一秒集中过期。
     *
     * @param baseSeconds   基础 TTL
     * @param jitterSeconds 抖动上限
     * @return 至少 1 秒的 TTL
     */
    private int withJitter(int baseSeconds, int jitterSeconds) {
        int jitter = jitterSeconds > 0
                ? ThreadLocalRandom.current().nextInt(jitterSeconds + 1)
                : 0;
        return Math.max(1, baseSeconds + jitter);
    }
}
