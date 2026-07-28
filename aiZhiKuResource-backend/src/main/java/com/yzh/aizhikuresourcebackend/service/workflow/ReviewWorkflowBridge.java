package com.yzh.aizhikuresourcebackend.service.workflow;

import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.service.WorkflowService;
import com.yzh.aizhikuresourcebackend.service.review.AuditableResource;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 审核 → 工作流桥接器
 * 在资源事务提交后异步判断是否需要创建工作流实例
 * 与 `fillReviewInfo` 解耦，避免在审核判定逻辑中耦合工作流创建。
 *
 * @author yzh
 * @since 2026/7/27
 */
@Component
@Slf4j
public class ReviewWorkflowBridge {

    @Resource
    private WorkflowService workflowService;

    @Resource
    private RedissonClient redissonClient;

    private static final String WF_LOCK_PREFIX = "aiZhiKu:wf:create:";

    /**
     * 在资源上传/编辑事务提交后调用（不可在事务内直接调用）。
     * 判断：如果资源进入了待审状态（reviewStatus=REVIEWING），则按空间类型创建对应的工作流实例。
     *
     * @param resource       可审核资源（事务提交后的实体快照，此时 visibility 已变更为 SHARED）
     * @param applicantId    申请人 ID
     * @param prevVisibility 申请前的可见性，由调用方（ServiceImpl）在修改 visibility 之前捕获并传入。
     *                       - 编辑场景：传旧值（如 "private" / "team"），拒绝时精确还原
     *                       - 上传场景：资源新建，无历史状态，传 null 即可
     */
    public void bridgeAfterCommit(AuditableResource resource, Long applicantId, String prevVisibility) {
        if (!Objects.equals(resource.getReviewStatus(), ReviewStatusEnum.REVIEWING.getValue())) {
            return; // 自动通过，无需工作流
        }
        String bizType = resource.getTargetType().getValue();
        Long bizId = resource.getTargetId();
        String lockKey = WF_LOCK_PREFIX + bizType + ":" + bizId;
        RLock lock = redissonClient.getLock(lockKey);

        try {
            // waitTime = 0 （不等锁），leaseTime = 10s （持锁上限，兜底防死锁）
            // 10s 的 原因是 startAudit 事务通常在 1s 内完成并提交，10s 够用
            if (!lock.tryLock(0, 10, TimeUnit.SECONDS)) {
                log.info("工作流创建锁被占用，跳过工作流创建: bizType={}, bizId={}", bizType, bizId);
                return;
            }
            // findPendingInstance 在锁内执行，与 startAudit 的 insert 之间 无并发关系
            // DB 唯一约束 uk_biz_pending 作为最终兜底的（见 startAudit 的 DuplicateKeyException 处理）
            Long existingId = workflowService.findPendingInstance(bizType, bizId);
            if (existingId != null) {
                log.info("资源已有进行中工作流，复用: bizType={}, bizId={}, instanceId={}", bizType, bizId, existingId);
                return;
            }
            // 创建工作流实例
            WorkflowInstance workflowInstance = workflowService.startAudit(bizType, bizId, applicantId, resource.getSpaceId(), prevVisibility);
            log.info("审核工作流已创建: bizType={}, bizId={}, instanceId={}", bizType, bizId, workflowInstance.getId());

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("工作流创建被中断: bizType={}, bizId={}", bizType, bizId);
        } catch (Exception e) {
            log.error("工作流创建异常: bizType={}, bizId={}", bizType, bizId, e);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}