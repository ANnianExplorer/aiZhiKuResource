package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheStore;
import com.yzh.aizhikuresourcebackend.service.LikeCountService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 点赞命令提交后的缓存与计数维护。
 *
 * <p>本类只在事务提交后调用：HTTP 路径由 {@code LikeCommandServiceImpl} 在
 * 策略返回后调用；MQ 路径由 {@code LikeConsumer} 在批量事务返回后逐条调用。
 * 禁止把这段逻辑挪进 {@link LikeApplyService}，否则回滚会留下脏缓存。
 *
 * <p>整段是旁路：版本解析或缓存组件异常只降级为“下次读回源”，
 * 不能让已经提交的点赞命令对调用方表现为失败（决策 D15/D22）。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
@Slf4j
public class LikePostCommitMaintainer {

    @Resource
    private LikeCacheStore cacheStore;

    @Resource
    private LikeCountService likeCountService;

    @Resource
    private LikeProperties properties;

    @Resource
    private CommonCacheManager commonCacheManager;

    /**
     * 维护单条命令提交后的副作用。
     *
     * @param command 已执行的命令
     * @param mode    写入模式
     * @param result  命令结果
     */
    public void maintain(LikeCommand command, LikeWriteMode mode, LikeCommandResultVO result) {
        if (result == null) {
            return;
        }
        try {
            long targetId = command.targetIdLong();
            // 旧管理端统计仍读 2h 快照；只有真正改变状态才失效，同态命令只推进版本，不动计数。
            if (result.changed()) {
                invalidateLegacyLikeCount(command.targetType(), targetId);
                cacheStore.deleteCount(command.targetType(), targetId);
                maintainRealtimeCount(command, mode);
            }
            if (result.resultVersion() == null || result.resultLiked() == null) {
                return;
            }
            // APPLIED 是本次写入的新版本；CONFLICT 返回的是当前权威版本，回填可减少下一次读回源。
            if (result.status() == LikeCommandStatusEnum.APPLIED
                    || result.status() == LikeCommandStatusEnum.CONFLICT) {
                long version;
                try {
                    version = Long.parseLong(result.resultVersion());
                } catch (NumberFormatException e) {
                    // 结果版本违反契约时只放弃回填，不影响命令结果；下一次读会回源 MySQL。
                    log.warn("点赞命令结果版本格式非法，跳过状态缓存回填: version={}",
                            result.resultVersion());
                    return;
                }
                cacheStore.putState(command.userIdLong(), command.targetType(), targetId,
                        version, result.resultLiked());
            }
        } catch (Exception e) {
            // 缓存维护是旁路，失败只降级为下次读回源，不能反向影响已提交的命令。
            log.warn("写命令后维护点赞缓存失败: target={}:{}",
                    command.targetType(), command.targetId(), e);
        }
    }

    /**
     * 维护实时计数。
     *
     * <p>Redis/MQ 模式且实时计数开启：只追加 delta，事务内已经不写
     * {@code resource_like_count}；其他模式（MySQL / 实时计数关闭）：
     * DB 检查点已经变化，删除 base 让下一次读回源新值。
     *
     * @param command 已执行的命令
     * @param mode    写入模式
     */
    private void maintainRealtimeCount(LikeCommand command, LikeWriteMode mode) {
        // 批量模式的计数事件已经和关系/回执同事务落库，提交后不再写 Redis delta。
        if (properties.getCount().isBatchEnabled()) {
            return;
        }
        String targetType = command.targetType();
        long targetId = command.targetIdLong();
        boolean realtimeMode = mode == LikeWriteMode.REDIS || mode == LikeWriteMode.MQ;
        if (realtimeMode && properties.getCount().isEnabled()) {
            // changed=true 时 command.liked() 就是本次目标状态，符号不会错。
            likeCountService.addDelta(targetType, targetId, command.liked() ? 1 : -1);
        } else {
            // DB 检查点已更新：base 可能还是旧值，删掉让下一次读回源。
            likeCountService.deleteBase(targetType, targetId);
        }
    }

    /**
     * 失效旧管理端计数快照。
     *
     * <p>Stage 1 的管理端统计仍读 {@code CACHE_RESOURCE_LIKE_COUNT}；
     * 失效失败只影响旧快照的 2 小时 TTL，不影响 MySQL 权威数据，因此吞掉异常并告警。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     */
    private void invalidateLegacyLikeCount(String targetType, long targetId) {
        String key = targetType + ":" + targetId;
        try {
            commonCacheManager.invalidate(CommonCacheManager.CACHE_RESOURCE_LIKE_COUNT,
                    key, CommonCacheManager.CacheLevel.DISTRIBUTED);
            // 旧管理端 recent7 统计也是 2h 快照；只删总量会让“最近 7 天点赞”脏读最多 2h。
            commonCacheManager.invalidate(CommonCacheManager.CACHE_RESOURCE_LIKE_COUNT,
                    key + ":recent7", CommonCacheManager.CacheLevel.DISTRIBUTED);
        } catch (Exception e) {
            log.warn("旧点赞计数快照失效失败: target={}:{}", targetType, targetId, e);
        }
    }
}
