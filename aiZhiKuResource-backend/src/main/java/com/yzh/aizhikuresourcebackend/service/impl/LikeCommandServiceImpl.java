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
import com.yzh.aizhikuresourcebackend.manager.like.LikeAdmission;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeTargetChecker;
import com.yzh.aizhikuresourcebackend.service.LikeCommandService;
import com.yzh.aizhikuresourcebackend.service.LikeCountService;
import com.yzh.aizhikuresourcebackend.service.like.LikePostCommitMaintainer;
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
    private LikeTargetChecker targetChecker;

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
    private LikePostCommitMaintainer postCommitMaintainer;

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

        long startNanos = System.nanoTime();
        LikeCommandResultVO result = strategy.submit(command, ip, userAgent);
        // 提交后副作用统一交给维护器：MQ 消费者走同一个组件，避免两套缓存/计数规则。
        postCommitMaintainer.maintain(command, mode, result);
        recordCommandMetric(mode, result, (System.nanoTime() - startNanos) / 1_000_000L);
        return result;
    }

    /**
     * 记录命令指标；指标异常不能改变已经成功的业务结果。
     *
     * @param mode          写入模式
     * @param result        命令结果
     * @param elapsedMillis 策略与提交后维护的总耗时
     */
    private void recordCommandMetric(LikeWriteMode mode, LikeCommandResultVO result, long elapsedMillis) {
        if (result == null || result.status() == null) {
            return;
        }
        try {
            metrics.command(mode, result.status());
            metrics.commandDuration(mode, result.status(), elapsedMillis);
        } catch (Exception e) {
            log.warn("记录点赞命令指标失败: mode={}, status={}", mode, result.status(), e);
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
     * 查询点赞状态，先校验访问权限，再按配置读取缓存或 MySQL。
     *
     * <p>缓存用于展示和提供期望版本，真正写入由版本 CAS 裁决。
     *
     * @param userId     用户 ID
     * @param targetType 资源类型
     * @param targetId   资源 ID（十进制字符串）
     * @return 状态快照
     */
    @Override
    public LikeStateVO findState(long userId, String targetType, String targetId) {
        return findState(userId, targetType, targetId, false);
    }

    @Override
    public LikeStateVO findState(long userId, String targetType, String targetId,
                                 boolean freshCount) {
        long id = LikeCommandValidator.positive(targetId);
        ThrowUtils.throwIf(!targetChecker.canInteract(userId, targetType, id, false),
                ErrorCode.FORBIDDEN_ERROR, "无权限查看该资源的点赞状态");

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
        if (properties.getCount().isBatchEnabled()) {
            // Phase B1：有效计数 = 检查点 + pending；fresh 供 APPLIED 后强读校准。
            count = likeCountService.getCount(targetType, id, freshCount);
        } else if (properties.getCount().isEnabled()) {
            // Stage 3：base + delta，写后立即可见。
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
        ThrowUtils.throwIf(!targetChecker.canInteract(userId, targetType, targetId, false),
                ErrorCode.NOT_FOUND_ERROR, "资源不存在或不可访问");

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

}
