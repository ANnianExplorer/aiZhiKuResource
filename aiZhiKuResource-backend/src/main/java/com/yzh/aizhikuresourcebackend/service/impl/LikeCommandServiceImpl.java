package com.yzh.aizhikuresourcebackend.service.impl;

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
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.service.LikeCommandService;
import com.yzh.aizhikuresourcebackend.service.like.LikeWriteStrategy;
import com.yzh.aizhikuresourcebackend.utils.LikeCommandValidator;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * 点赞命令服务实现。
 *
 * <p>职责边界：只做模式路由、旧接口适配和事务外缓存失效；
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
    private CommonCacheManager commonCacheManager;

    @Override
    public LikeCommandResultVO submit(long userId, LikeCommandRequest request,
                                      LikeWriteMode mode, String ip, String userAgent) {
        ThrowUtils.throwIf(request == null || mode == null, ErrorCode.PARAMS_ERROR);
        LikeCommand command = request.command(userId);

        // 策略查找方式与 LoginServiceImpl 一致：新增模式只加一个 Bean，不改这里。
        LikeWriteStrategy strategy = likeWriteStrategies.stream()
                .filter(item -> item.supportMode() == mode)
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAMS_ERROR,
                        "不支持的点赞写入模式: " + mode));

        LikeCommandResultVO result = strategy.submit(command, ip, userAgent);
        // 旧管理端统计仍读 2h 快照；只有真正改变状态才失效，同态命令只推进版本，不动计数。
        if (result.changed()) {
            invalidateLegacyLikeCount(command.targetType(), command.targetIdLong());
        }
        return result;
    }

    @Override
    public LikeCommandResultVO findResult(long userId, String requestId) {
        LikeCommandValidator.validateRequestId(requestId);
        LikeStore.Receipt receipt = store.findReceipt(userId, requestId);
        return receipt == null
                ? LikeCommandResultVO.pending(requestId, LikeCommandStatusEnum.UNKNOWN)
                : receipt.result();
    }

    @Override
    public LikeStateVO findState(long userId, String targetType, String targetId) {
        LikeCommandValidator.table(targetType);
        long id = LikeCommandValidator.positive(targetId);
        LikeStore.Relation relation = store.relation(userId, targetType, id);
        long count = store.count(targetType, id);
        return new LikeStateVO(true, relation.liked(), Long.toString(relation.version()),
                Long.toString(count));
    }

    @Override
    public LikeCommandResultVO toggleSync(long userId, String targetType, long targetId,
                                          String ip, String userAgent) {
        // 旧 toggle 没有 version 入参：先读当前状态，再生成“相反目标状态”的命令。
        // 并发点击可能命中 CONFLICT；下面用最新状态兜底，保证旧接口仍返回 boolean。
        LikeStore.Relation relation = store.relation(userId, targetType, targetId);
        String requestId = UUID.randomUUID().toString();
        LikeCommandRequest request = new LikeCommandRequest(requestId, targetType,
                Long.toString(targetId), !relation.liked(), Long.toString(relation.version()));
        LikeCommandResultVO result = submit(userId, request, LikeWriteMode.MYSQL, ip, userAgent);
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
