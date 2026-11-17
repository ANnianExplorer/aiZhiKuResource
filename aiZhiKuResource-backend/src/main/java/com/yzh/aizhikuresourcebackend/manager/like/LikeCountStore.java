package com.yzh.aizhikuresourcebackend.manager.like;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Stage 3 实时计数的 Redis 原语。
 *
 * <p>本类只负责 delta Hash、检查点 base、排水 WAL 的读写与 Lua 原子操作，
 * 不包含“什么时候写、什么时候排水”的业务判断；所有异常在这里吞掉并打点，
 * 保证 Redis 故障时读数退化为 MySQL 检查点，而不是让点赞接口失败（决策 D15/D22）。
 *
 * <p>关键约束：
 * <ul>
 *   <li>Redis 5.0.14：没有 field 级 TTL，delta Hash 不设 TTL；</li>
 *   <li>禁止 {@code KEYS}，WAL 扫描一律 {@code SCAN}，delta 遍历一律 {@code HSCAN}；</li>
 *   <li>取走 delta 必须和写 WAL、累加 base 在同一个 Lua 内完成，避免进程崩溃丢增量。</li>
 * </ul>
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
@Slf4j
public class LikeCountStore {

    /**
     * 累加 delta；归零时删除字段，避免空字段长期堆积。
     *
     * <p>ARGV[1]=field，ARGV[2]=delta。
     */
    private static final DefaultRedisScript<Long> ADD_DELTA = new DefaultRedisScript<>("""
            local value = redis.call('HINCRBY', KEYS[1], ARGV[1], ARGV[2])
            if value == 0 then
              redis.call('HDEL', KEYS[1], ARGV[1])
            end
            return value
            """, Long.class);

    /**
     * 原子取走一个资源的 delta：HGET + HDEL + HSET WAL + INCRBY base。
     *
     * <p>KEYS[1]=delta Hash，KEYS[2]=WAL Hash，KEYS[3]=base String；
     * ARGV[1]=field，ARGV[2]=WAL TTL 秒。
     *
     * <p>所有校验都在写操作之前完成：Lua 不会回滚已经执行的写命令，
     * 如果 INCRBY 因脏值报错，前面的 HDEL/HSET 会留下半成品。
     *
     * <p>返回：{@code n}=无 delta，{@code m}=base 缺失，{@code b}=base 脏值，
     * {@code d}=delta 脏值，{@code v:<value>}=已取走。
     */
    private static final DefaultRedisScript<String> TAKE_DELTA = new DefaultRedisScript<>("""
            local field = ARGV[1]
            local value = redis.call('HGET', KEYS[1], field)
            if not value then return 'n' end
            local base = redis.call('GET', KEYS[3])
            if not base then return 'm' end
            if not string.match(base, '^-?%d+$') then return 'b' end
            if not string.match(value, '^-?%d+$') then return 'd' end
            redis.call('HDEL', KEYS[1], field)
            redis.call('HSET', KEYS[2], field, value)
            redis.call('INCRBY', KEYS[3], tonumber(value))
            redis.call('EXPIRE', KEYS[2], ARGV[2])
            return 'v:' .. value
            """, String.class);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private LikeMetrics metrics;

    /**
     * 取走结果。
     */
    public enum TakeStatus {
        /** 成功取走一个非零 delta。 */
        TAKEN,
        /** 字段不存在（可能已被其他轮次取走）。 */
        NO_DELTA,
        /** base 不存在，调用方应先建 base；delta 保留。 */
        BASE_MISSING,
        /** base 含非整数值；删除 base 后可由下一轮回源重建。 */
        INVALID_BASE,
        /** delta 含非整数值；无法安全应用，删除脏字段由对账收敛。 */
        INVALID_DELTA,
        /** Redis 异常。 */
        ERROR
    }

    /**
     * 取走结果详情。
     *
     * @param status 状态
     * @param value  取走的 delta；仅 {@link TakeStatus#TAKEN} 有意义
     */
    public record TakeResult(TakeStatus status, long value) {

        public static TakeResult taken(long value) {
            return new TakeResult(TakeStatus.TAKEN, value);
        }

        public static TakeResult of(TakeStatus status) {
            return new TakeResult(status, 0L);
        }
    }

    /**
     * 累加资源增量。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param delta      增量，可为负；0 直接忽略
     * @return true=写入成功或无需写入；false=Redis 异常
     */
    public boolean addDelta(String targetType, long targetId, int delta) {
        if (delta == 0) {
            return true;
        }
        String field = LikeCacheKeys.countField(targetType, targetId);
        try {
            stringRedisTemplate.execute(ADD_DELTA, List.of(LikeCacheKeys.countDelta()),
                    field, Integer.toString(delta));
            metrics.countAccess("delta", "put");
            return true;
        } catch (Exception e) {
            metrics.countAccess("delta", "error");
            log.warn("累加点赞计数 delta 失败: target={}:{} delta={}", targetType, targetId, delta, e);
            return false;
        }
    }

    /**
     * 读取资源当前待排水增量。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 增量；字段不存在返回 empty；脏值删除后返回 empty
     */
    public OptionalLong getDelta(String targetType, long targetId) {
        String field = LikeCacheKeys.countField(targetType, targetId);
        try {
            Object raw = stringRedisTemplate.opsForHash().get(LikeCacheKeys.countDelta(), field);
            if (raw == null) {
                metrics.countAccess("delta", "miss");
                return OptionalLong.empty();
            }
            long value = Long.parseLong(raw.toString());
            metrics.countAccess("delta", "hit");
            return OptionalLong.of(value);
        } catch (NumberFormatException e) {
            deleteDeltaField(field);
            metrics.countAccess("delta", "error");
            log.warn("点赞计数 delta 脏值，已删除: field={}", field);
            return OptionalLong.empty();
        } catch (Exception e) {
            metrics.countAccess("delta", "error");
            log.debug("读取点赞计数 delta 失败: field={}", field, e);
            return OptionalLong.empty();
        }
    }

    /**
     * 判断资源是否有在途增量；对账用它跳过会与排水竞态的资源。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return true=存在非空 delta
     */
    public boolean hasDelta(String targetType, long targetId) {
        try {
            return stringRedisTemplate.opsForHash().hasKey(LikeCacheKeys.countDelta(),
                    LikeCacheKeys.countField(targetType, targetId));
        } catch (Exception e) {
            metrics.countAccess("delta", "error");
            log.debug("判断点赞计数 delta 失败: target={}:{}", targetType, targetId, e);
            return false;
        }
    }

    /**
     * 待排水字段数，用于 Gauge 与状态接口。
     *
     * @return HLEN；Redis 异常返回 -1
     */
    public long pendingFields() {
        try {
            Long size = stringRedisTemplate.opsForHash().size(LikeCacheKeys.countDelta());
            return size == null ? 0L : size;
        } catch (Exception e) {
            log.debug("读取点赞计数待排水字段数失败", e);
            return -1L;
        }
    }

    /**
     * HSCAN 取一批 delta 字段。
     *
     * @param limit 最多返回字段数；{@code <=0} 表示不限制（仅维护任务使用）
     * @return 字段集合；Redis 异常返回空集合
     */
    public Set<String> scanDeltaFields(int limit) {
        Set<String> fields = new LinkedHashSet<>();
        try (Cursor<Map.Entry<Object, Object>> cursor = stringRedisTemplate.opsForHash()
                .scan(LikeCacheKeys.countDelta(),
                        ScanOptions.scanOptions().count(limit > 0 ? limit : 200).build())) {
            while (cursor.hasNext() && (limit <= 0 || fields.size() < limit)) {
                fields.add(String.valueOf(cursor.next().getKey()));
            }
        } catch (Exception e) {
            metrics.countAccess("delta", "error");
            log.warn("HSCAN 点赞计数 delta 失败", e);
        }
        return fields;
    }

    /**
     * 删除一个 delta 字段；脏字段清理使用。
     *
     * @param field {@code targetType:targetId}
     */
    public void deleteDeltaField(String field) {
        try {
            stringRedisTemplate.opsForHash().delete(LikeCacheKeys.countDelta(), field);
        } catch (Exception e) {
            log.debug("删除点赞计数 delta 字段失败: field={}", field, e);
        }
    }

    /**
     * 原子取走一个资源的 delta，写入 WAL 并累加 base。
     *
     * @param targetType   资源类型
     * @param targetId     资源 ID
     * @param batchId      排水批次号
     * @param walTtlHours  WAL 保留小时数
     * @return 取走结果
     */
    public TakeResult takeDelta(String targetType, long targetId, String batchId, int walTtlHours) {
        String field = LikeCacheKeys.countField(targetType, targetId);
        try {
            String result = stringRedisTemplate.execute(TAKE_DELTA,
                    List.of(LikeCacheKeys.countDelta(),
                            LikeCacheKeys.countWal(batchId),
                            LikeCacheKeys.countBase(targetType, targetId)),
                    field, Long.toString(Math.max(1, walTtlHours) * 3600L));
            if (result == null) {
                return TakeResult.of(TakeStatus.ERROR);
            }
            if ("n".equals(result)) {
                return TakeResult.of(TakeStatus.NO_DELTA);
            }
            if ("m".equals(result)) {
                return TakeResult.of(TakeStatus.BASE_MISSING);
            }
            if ("b".equals(result)) {
                metrics.countAccess("base", "error");
                log.warn("点赞计数 base 含非整数，跳过: field={}", field);
                return TakeResult.of(TakeStatus.INVALID_BASE);
            }
            if ("d".equals(result)) {
                metrics.countAccess("delta", "error");
                log.warn("点赞计数 delta 含非整数，跳过: field={}", field);
                return TakeResult.of(TakeStatus.INVALID_DELTA);
            }
            if (result.startsWith("v:")) {
                return TakeResult.taken(Long.parseLong(result.substring(2)));
            }
            return TakeResult.of(TakeStatus.ERROR);
        } catch (Exception e) {
            metrics.countAccess("delta", "error");
            log.warn("取走点赞计数 delta 失败: field={} batch={}", field, batchId, e);
            return TakeResult.of(TakeStatus.ERROR);
        }
    }

    /**
     * 读取 base；miss 返回 empty。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 检查点缓存值
     */
    public OptionalLong getBase(String targetType, long targetId) {
        String key = LikeCacheKeys.countBase(targetType, targetId);
        try {
            String raw = stringRedisTemplate.opsForValue().get(key);
            if (raw == null) {
                metrics.countAccess("base", "miss");
                return OptionalLong.empty();
            }
            metrics.countAccess("base", "hit");
            return OptionalLong.of(Long.parseLong(raw));
        } catch (NumberFormatException e) {
            try {
                stringRedisTemplate.delete(key);
            } catch (Exception ignored) {
                // 删除失败由 TTL 兜底。
            }
            metrics.countAccess("base", "error");
            log.warn("点赞计数 base 脏值，已删除: key={}", key);
            return OptionalLong.empty();
        } catch (Exception e) {
            metrics.countAccess("base", "error");
            log.debug("读取点赞计数 base 失败: key={}", key, e);
            return OptionalLong.empty();
        }
    }

    /**
     * 仅当 base 不存在时回填，避免覆盖排水刚累加的新值。
     *
     * @param targetType    资源类型
     * @param targetId      资源 ID
     * @param count         检查点值
     * @param ttlSeconds    TTL 秒
     * @return true=本次写入成功
     */
    public boolean putBaseIfAbsent(String targetType, long targetId, long count, int ttlSeconds) {
        String key = LikeCacheKeys.countBase(targetType, targetId);
        try {
            Boolean applied = stringRedisTemplate.opsForValue().setIfAbsent(
                    key, Long.toString(count), Duration.ofSeconds(Math.max(1, ttlSeconds)));
            if (Boolean.TRUE.equals(applied)) {
                metrics.countAccess("base", "put");
                return true;
            }
            return false;
        } catch (Exception e) {
            metrics.countAccess("base", "error");
            log.debug("回填点赞计数 base 失败: key={}", key, e);
            return false;
        }
    }

    /**
     * base 是否存在；排水前用它判断是否需要先回源检查点。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return true=存在
     */
    public boolean hasBase(String targetType, long targetId) {
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.hasKey(
                    LikeCacheKeys.countBase(targetType, targetId)));
        } catch (Exception e) {
            log.debug("判断点赞计数 base 是否存在失败: target={}:{}", targetType, targetId, e);
            return false;
        }
    }

    /**
     * 删除 base；MySQL 模式改计数、对账覆盖检查点后调用。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     */
    public void deleteBase(String targetType, long targetId) {
        try {
            stringRedisTemplate.delete(LikeCacheKeys.countBase(targetType, targetId));
        } catch (Exception e) {
            log.debug("删除点赞计数 base 失败: target={}:{}", targetType, targetId, e);
        }
    }

    /**
     * 尝试获取 base 回源租约；抢不到直接读 DB，不回填。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param leaseMillis 租约毫秒
     * @return true=抢到
     */
    public boolean tryAcquireBaseLease(String targetType, long targetId, long leaseMillis) {
        try {
            Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(
                    LikeCacheKeys.countBaseLease(targetType, targetId), "1",
                    Duration.ofMillis(Math.max(1, leaseMillis)));
            return Boolean.TRUE.equals(acquired);
        } catch (Exception e) {
            metrics.countAccess("base", "error");
            log.debug("获取点赞计数 base 租约失败: target={}:{}", targetType, targetId, e);
            return false;
        }
    }

    /**
     * 读取 WAL 批次内容。
     *
     * @param batchId 批次号
     * @return field → delta；不存在返回空 Map
     */
    public Map<String, Long> readWal(String batchId) {
        Map<String, Long> result = new LinkedHashMap<>();
        try {
            Map<Object, Object> raw = stringRedisTemplate.opsForHash()
                    .entries(LikeCacheKeys.countWal(batchId));
            raw.forEach((key, value) -> {
                try {
                    result.put(String.valueOf(key), Long.parseLong(String.valueOf(value)));
                } catch (NumberFormatException e) {
                    log.warn("点赞计数 WAL 脏值，跳过: batch={} field={} value={}",
                            batchId, key, value);
                }
            });
            return result;
        } catch (Exception e) {
            log.warn("读取点赞计数 WAL 失败: batch={}", batchId, e);
            return Map.of();
        }
    }

    /**
     * 删除 WAL；DB 已提交或批次已应用后调用。
     *
     * @param batchId 批次号
     */
    public void deleteWal(String batchId) {
        try {
            stringRedisTemplate.delete(LikeCacheKeys.countWal(batchId));
        } catch (Exception e) {
            log.warn("删除点赞计数 WAL 失败: batch={}", batchId, e);
        }
    }

    /**
     * 扫描待恢复的 WAL key；禁止 KEYS。
     *
     * @param limit 最多返回数量
     * @return WAL key 列表
     */
    public List<String> scanWalKeys(int limit) {
        List<String> keys = new ArrayList<>();
        if (limit <= 0) {
            return keys;
        }
        try (Cursor<String> cursor = stringRedisTemplate.scan(ScanOptions.scanOptions()
                .match(LikeCacheKeys.countWalPattern())
                .count(Math.max(limit, 100))
                .build())) {
            while (cursor.hasNext() && keys.size() < limit) {
                keys.add(cursor.next());
            }
        } catch (Exception e) {
            log.warn("SCAN 点赞计数 WAL 失败", e);
        }
        return keys;
    }

    /**
     * 是否存在未确认的 WAL。
     *
     * @return true=存在
     */
    public boolean hasWal() {
        return !scanWalKeys(1).isEmpty();
    }
}
