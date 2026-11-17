package com.yzh.aizhikuresourcebackend.service.impl;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.LikeCommandRequest;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeStateVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.manager.like.LikeAdmission;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.service.LikeCommandService;
import com.yzh.aizhikuresourcebackend.service.LikeCountService;
import com.yzh.aizhikuresourcebackend.service.like.LikeWriteStrategy;
import com.yzh.aizhikuresourcebackend.utils.LikeCommandValidator;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * 点赞命令服务实现。
 *
 * <p>职责边界：做模式路由、写命令限流、旧接口适配和事务外缓存维护；
 * 回执/版本/关系的裁决全部在
 * {@link com.yzh.aizhikuresourcebackend.service.like.LikeApplyService}。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Service
@Slf4j
public class LikeCommandServiceImpl implements LikeCommandService {

    /**
     * 三路策略由 Spring 按类型注入；查找方式与
     * {@code LoginServiceImpl} 的 {@code List<LoginStrategy>} 一致。
     */
    @Resource
    private List<LikeWriteStrategy> likeWriteStrategies;

    @Resource
    private LikeStore store;

    @Resource
    private LikeAdmission admission;

    @Resource
    private LikeCacheStore cacheStore;

    @Resource
    private LikeMetrics metrics;

    @Resource
    private LikeCountService likeCountService;

    @Resource
    private LikeProperties properties;

    @Resource
    private CommonCacheManager commonCacheManager;

    @Override
    public LikeCommandResultVO submit(long userId, LikeCommandRequest request,
                                      LikeWriteMode mode, String ip, String userAgent) {
        ThrowUtils.throwIf(request == null || mode == null, ErrorCode.PARAMS_ERROR);
        LikeCommand command = request.command(userId);

        // 先限流再进事务：被限流的请求不应产生回执/版本副作用。
        admission.check(userId, ip);
        return execute(command, mode, ip, userAgent);
    }

    /**
     * 执行已通过准入的命令。
     *
     * <p>把“策略路由 + 指标 + 缓存维护”从 {@link #submit} 抽出来，
     * 让旧 toggle 能在读 DB 之前先做限流，同时避免二次消耗限流额度。
     *
     * @param command   已校验命令
     * @param mode      写入模式
     * @param ip        客户端 IP
     * @param userAgent 客户端 UA
     * @return 命令结果
     */
    private LikeCommandResultVO execute(LikeCommand command, LikeWriteMode mode,
                                        String ip, String userAgent) {
        // 策略查找方式与 LoginServiceImpl 一致：新增模式只加一个 Bean，不改这里。
        LikeWriteStrategy strategy = likeWriteStrategies.stream()
                .filter(item -> item.supportMode() == mode)
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAMS_ERROR,
                        "不支持的点赞写入模式: " + mode));

        LikeCommandResultVO result = strategy.submit(command, ip, userAgent);
        recordCommandMetric(mode, result);
        maintainCacheAfterWrite(command, mode, result);
        return result;
    }

    /**
     * 记录命令指标；指标异常不能改变已经成功的业务结果。
     *
     * @param mode   写入模式
     * @param result 命令结果
     */
    private void recordCommandMetric(LikeWriteMode mode, LikeCommandResultVO result) {
        if (result == null || result.status() == null) {
            return;
        }
        try {
            metrics.command(mode, result.status());
        } catch (Exception e) {
            log.warn("记录点赞命令指标失败: mode={}, status={}", mode, result.status(), e);
        }
    }

    /**
     * 写命令提交后的缓存维护。
     *
     * <p>此处已在事务提交之后：策略内部的 {@code @Transactional} 方法返回时 Spring
     * 代理已经 commit。禁止把这段逻辑挪进 {@code LikeApplyService}，否则回滚会留下脏缓存。
     *
     * <p>整段包在 try/catch 中：版本字符串解析或缓存组件异常都不能让已经提交的
     * 点赞命令对调用方表现为失败（决策 D15）。
     *
     * @param command 已执行的命令
     * @param mode    写入模式
     * @param result  命令结果
     */
    private void maintainCacheAfterWrite(LikeCommand command, LikeWriteMode mode,
                                         LikeCommandResultVO result) {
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
     * <p>Redis 模式且实时计数开启：只追加 delta，事务内已经不写
     * {@code resource_like_count}；
     * 其他模式（MySQL / 实时计数关闭 / 后续 MQ 默认分支）：DB 检查点已经变化，
     * 删除 base 让下一次读回源新值。
     *
     * <p>本方法在 {@code maintainCacheAfterWrite} 的 try/catch 内执行，
     * delta 写失败只影响计数新鲜度，不影响命令结果（D22）。
     *
     * @param command 已执行的命令
     * @param mode    写入模式
     */
    private void maintainRealtimeCount(LikeCommand command, LikeWriteMode mode) {
        String targetType = command.targetType();
        long targetId = command.targetIdLong();
        if (mode == LikeWriteMode.REDIS && properties.getCount().isEnabled()) {
            // changed=true 时 command.liked() 就是本次目标状态，符号不会错。
            likeCountService.addDelta(targetType, targetId, command.liked() ? 1 : -1);
        } else {
            // DB 检查点已更新：base 可能还是旧值，删掉让下一次读回源。
            likeCountService.deleteBase(targetType, targetId);
        }
    }

    @Override
    public LikeCommandResultVO findResult(long userId, String requestId) {
        LikeCommandValidator.validateRequestId(requestId);
        LikeStore.Receipt receipt = store.findReceipt(userId, requestId);
        return receipt == null
                ? LikeCommandResultVO.pending(requestId, LikeCommandStatusEnum.UNKNOWN)
                : receipt.result();
    }

    /**
     * 查询点赞状态；缓存优先，未命中回源 MySQL。
     *
     * <p>状态缓存命中时不校验 DB：状态是“展示 + 下次命令的期望版本”，
     * 真正写入仍由 {@code LikeApplyService} 的版本 CAS 裁决；缓存陈旧最多
     * 让下一条命令收到一次 CONFLICT，旧 toggle 已在该分支回读最新状态。
     *
     * @param userId     用户 ID
     * @param targetType 资源类型
     * @param targetId   资源 ID（十进制字符串）
     * @return 状态快照
     */
    @Override
    public LikeStateVO findState(long userId, String targetType, String targetId) {
        LikeCommandValidator.table(targetType);
        long id = LikeCommandValidator.positive(targetId);

        LikeStore.Relation relation;
        Optional<LikeCacheStore.CachedState> cached = cacheStore.getState(userId, targetType, id);
        if (cached.isPresent()) {
            metrics.cache("state", "hit");
            relation = new LikeStore.Relation(cached.get().liked(), cached.get().version());
        } else {
            metrics.cache("state", "miss");
            relation = store.relation(userId, targetType, id);
            cacheStore.putState(userId, targetType, id, relation.version(), relation.liked());
        }

        long count;
        if (properties.getCount().isEnabled()) {
            // Stage 3：base + delta，写后立即可见；base miss 由计数服务回源检查点。
            count = likeCountService.getCount(targetType, id);
        } else {
            // 回退路径：Stage 2 的 30 秒快照 + 回源租约。
            OptionalLong cachedCount = cacheStore.getCount(targetType, id);
            if (cachedCount.isPresent()) {
                metrics.cache("count", "hit");
                count = cachedCount.getAsLong();
            } else {
                metrics.cache("count", "miss");
                if (cacheStore.tryAcquireCountLease(targetType, id)) {
                    count = store.count(targetType, id);
                    cacheStore.putCount(targetType, id, count);
                } else {
                    // 别人正在重建：直接回源但不回填，避免过期瞬间重复 SET。
                    metrics.cache("count", "lease_skip");
                    count = store.count(targetType, id);
                }
            }
        }

        return new LikeStateVO(true, relation.liked(), Long.toString(relation.version()),
                Long.toString(count));
    }

    @Override
    public LikeCommandResultVO toggleSync(long userId, String targetType, long targetId,
                                          String ip, String userAgent) {
        // 旧 toggle 没有 version 入参，必须先读当前状态；但限流要放在读 DB 之前，
        // 否则旧接口洪峰会先打一次 MySQL 才被挡。execute 不再重复做 admission。
        admission.check(userId, ip);

        // 先读当前状态，再生成“相反目标状态”的命令。
        // 并发点击可能命中 CONFLICT；下面用最新状态兜底，保证旧接口仍返回 boolean。
        LikeStore.Relation relation = store.relation(userId, targetType, targetId);
        String requestId = UUID.randomUUID().toString();
        LikeCommandRequest request = new LikeCommandRequest(requestId, targetType,
                Long.toString(targetId), !relation.liked(), Long.toString(relation.version()));
        LikeCommand command = request.command(userId);
        LikeCommandResultVO result = execute(command, LikeWriteMode.MYSQL, ip, userAgent);
        if (result.status() == LikeCommandStatusEnum.CONFLICT) {
            LikeStore.Relation current = store.relation(userId, targetType, targetId);
            return new LikeCommandResultVO(requestId, LikeCommandStatusEnum.APPLIED,
                    Long.toString(current.version()), current.liked(), false);
        }
        return result;
    }

    /**
     * 失效旧管理端计数快照。
     *
     * <p>Stage 1 的管理端统计仍读 {@code CACHE_RESOURCE_LIKE_COUNT}；Stage 2/3 会替换这条旧读路径。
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
            // 旧管理端 recent7 统计也是 2h 快照；只删总量会让“最近 7 天点赞”脏读最多 2h
            commonCacheManager.invalidate(CommonCacheManager.CACHE_RESOURCE_LIKE_COUNT,
                    key + ":recent7", CommonCacheManager.CacheLevel.DISTRIBUTED);
        } catch (Exception e) {
            log.warn("旧点赞计数快照失效失败: target={}:{}", targetType, targetId, e);
        }
    }
}
