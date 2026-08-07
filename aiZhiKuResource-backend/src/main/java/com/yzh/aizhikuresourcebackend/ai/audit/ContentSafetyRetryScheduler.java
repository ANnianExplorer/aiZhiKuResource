package com.yzh.aizhikuresourcebackend.ai.audit;

import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.constant.ContentSafetyConstant;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.service.VideoService;
import com.yzh.aizhikuresourcebackend.service.review.ReviewService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 内容安全熔断补扫消费者
 * <p>
 * 闭环（2026-08-07 重构）：IMS 调用失败/熔断拒绝 → 调用方入队（payload 仅 type:id:scanType，无 URL 快照）→
 * 本任务每 5 分钟出队，<b>查实体 + resolveAccessUrl 现场重建新鲜 URL</b>（私有资源预签名永远不过期，根治
 * ImageDownloadError 死循环）→ 补扫仍失败则计数重入，同一资源最多 {@link #MAX_RETRY} 次后丢弃。
 * <p>
 * 失败路径：executeScan 异常上抛（不再有 fallback 吞异常），此处 catch 后 INCR 重试计数；
 * 成功路径（IMS pass 或违规落库）清计数，队列清空即停。
 * <p>
 * ⚠️ 必须跨 Bean 调用 executeScan：同类内 this.xxx() 会绕过 @CircuitBreaker 代理。
 *
 * @author yzh
 * @since 2026/8/6
 */
@Component
@Slf4j
public class ContentSafetyRetryScheduler {

    /** 每轮最多出队条数（熔断滑动窗口 5 次即开，50 条/轮足够覆盖单轮积压） */
    private static final int BATCH_SIZE = 50;

    /** 同一资源最大补扫次数（含首次入队后的各轮补扫；防 IMS 长期不可用时的无限重入） */
    private static final int MAX_RETRY = 3;

    /** 重试计数 TTL（1h）：资源 ID 不会在短期内复用，防计数残留导致误丢弃 */
    private static final long RETRY_COUNT_TTL_SECONDS = 3600;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ContentSafetyScanExecutor contentSafetyScanExecutor;

    @Resource
    private PictureService pictureService;

    @Resource
    private VideoService videoService;

    @Resource
    private FileAccessService fileAccessService;

    @Resource
    private ReviewService reviewService;

    @Scheduled(fixedDelay = 5 * 60 * 1000)            // 每 5 分钟
    @DistributedScheduledLock(key = "aiZhiKu:content-safety:retry", leaseSeconds = 300)
    public void consumeRetryQueue() {
        // ⚠️ 2026-08-06 修复：批量 LPOP（LPOP key count）需 Redis 6.2+，低版本报
        // "ERR wrong number of arguments for 'lpop'"。改为循环单条 LPOP（兼容所有版本）；
        // 多实例并发安全由 @DistributedScheduledLock 保证（同一时刻仅一个实例消费），单条出队无竞争。
        // 每轮最多 BATCH_SIZE 条：循环遇空队列提前退出，单条开销可忽略（5 分钟一轮）。
        List<String> items = new ArrayList<>(BATCH_SIZE);
        for (int i = 0; i < BATCH_SIZE; i++) {
            String item = stringRedisTemplate.opsForList().leftPop(ContentSafetyConstant.RETRY_QUEUE_KEY);
            if (item == null) {
                break;   // 队列为空
            }
            items.add(item);
        }
        if (items.isEmpty()) {
            return;
        }
        for (String item : items) {
            rescanItem(item);
        }
    }

    /**
     * 补扫单条队列载荷：解析 → 现场重建 URL → executeScan → 失败计数重入 / 成功清计数
     *
     * <p>载荷格式（2026-08-07 瘦身后）：type:id:scanType（旧 4 段含 URL 快照的载荷视为脏数据丢弃，
     * 已由用户清理 Redis 队列；此处兜底防御）。重试计数 key：retry-count:{type}:{id}。
     */
    private void rescanItem(String item) {
        // 载荷格式：type:id:scanType（无冒号歧义，直接 split）
        String[] parts = item.split(":", 3);
        if (parts.length != 3) {
            log.warn("[Layer0] 补扫队列脏数据，丢弃: {}", item);
            return;
        }
        String targetType = parts[0];
        Long targetId;
        try {
            targetId = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            log.warn("[Layer0] 补扫队列脏数据，丢弃: {}", item);
            return;
        }
        String scanType = parts[2];

        // 1. 现场重建新鲜媒体 URL（预签名不过期）；资源已删/不可解析 → 丢弃（不再重入，根治死循环）
        List<String> mediaUrls = rebuildMediaUrls(targetType, targetId, scanType);
        if (mediaUrls == null || mediaUrls.isEmpty()) {
            log.warn("[Layer0] 补扫跳过：资源不存在或无法重建媒体 URL，丢弃: {}#{}", targetType, targetId);
            clearRetryCount(targetType, targetId);
            return;
        }

        try {
            contentSafetyScanExecutor.executeScan(targetType, targetId, mediaUrls, scanType);
            // 成功（IMS pass 或违规落库）：清计数，队列自然清空
            clearRetryCount(targetType, targetId);
            log.info("[Layer0] 补扫完成: {}#{}, scanType={}, urls={}", targetType, targetId, scanType, mediaUrls);
        } catch (Exception e) {
            // IMS 调用失败或熔断拒绝：计数重入，超限丢弃（防 IMS 长期不可用时无限重试）
            int retry = incrementRetryCount(targetType, targetId);
            if (retry > MAX_RETRY) {
                clearRetryCount(targetType, targetId);
                log.warn("[Layer0] 补扫重试 {} 次仍失败，丢弃: {}#{}, err={}", MAX_RETRY, targetType, targetId, e.getMessage());
                return;
            }
            log.warn("[Layer0] 补扫失败，第 {}/{} 次重试: {}#{}, err={}", retry, MAX_RETRY, targetType, targetId, e.getMessage());
            stringRedisTemplate.opsForList().rightPush(ContentSafetyConstant.RETRY_QUEUE_KEY, item);
        }
    }

    /**
     * 现场重建扫描媒体 URL（替代旧 URL 快照——预签名 2h 过期是 ImageDownloadError 死循环根因）
     *
     * <p>picture → 原图 url；video → 封面 thumbnailUrl（关键帧列表只存在于转码事件、不入库，
     * 补扫退化为封面扫描，IMS 对封面的检出足以兜底主要内容安全风险）。
     * 公开性判断复用 reviewService.isResourcePublic（与上传即扫路径一致）。
     *
     * @return 新鲜可访问 URL 列表；资源不存在/类型不支持/无媒体可扫时返回 null
     */
    private List<String> rebuildMediaUrls(String targetType, Long targetId, String scanType) {
        ResourceTypeEnum typeEnum = ResourceTypeEnum.getByValue(targetType);
        if (typeEnum == null) {
            log.warn("[Layer0] 补扫未知资源类型: {}", targetType);
            return null;
        }
        return switch (typeEnum) {
            case PICTURE -> {
                Picture picture = pictureService.getById(targetId);   // @TableLogic 自动过滤已删
                if (picture == null) {
                    yield null;
                }
                if (!StringUtils.hasText(picture.getUrl())) {
                    yield null;
                }
                yield List.of(fileAccessService.resolveAccessUrl(
                        picture.getUrl(), reviewService.isResourcePublic(picture)));
            }
            case VIDEO -> {
                Video video = videoService.getById(targetId);
                if (video == null) {
                    yield null;
                }
                if (!StringUtils.hasText(video.getThumbnailUrl())) {
                    yield null;
                }
                yield List.of(fileAccessService.resolveAccessUrl(
                        video.getThumbnailUrl(), reviewService.isResourcePublic(video)));
            }
            default -> {
                log.warn("[Layer0] 补扫暂不支持的类型: {}", targetType);
                yield null;
            }
        };
    }

    private String retryCountKey(String targetType, Long targetId) {
        return ContentSafetyConstant.RETRY_QUEUE_KEY + ":retry-count:" + targetType + ":" + targetId;
    }

    private int incrementRetryCount(String targetType, Long targetId) {
        String key = retryCountKey(targetType, targetId);
        Long count = stringRedisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            stringRedisTemplate.expire(key, RETRY_COUNT_TTL_SECONDS, TimeUnit.SECONDS);
        }
        return count == null ? 0 : count.intValue();
    }

    private void clearRetryCount(String targetType, Long targetId) {
        stringRedisTemplate.delete(retryCountKey(targetType, targetId));
    }
}
