package com.yzh.aizhikuresourcebackend.service.workflow;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.AuditResultPushDTO;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.CancelPushDTO;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowApproval;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowActionTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.event.WorkflowCancelledEvent;
import com.yzh.aizhikuresourcebackend.domain.event.WorkflowCompleteEvent;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.service.*;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 工作流事件监听器
 * 监听工作流相关事件，并处理资源状态更新和通知发送
 *
 * @author yzh
 * @since 2026/7/28
 */
@Component
@Slf4j
public class WorkflowEventListener {

    @Resource
    private PictureService pictureService;

    @Resource
    private DocumentService documentService;

    @Resource
    private VideoService videoService;

    @Resource
    private ResourceRouter resourceRouter;

    @Resource
    private ResourceSpaceApplyService resourceSpaceApplyService;

    // 🆕 新增依赖注入
    @Resource
    private WechatPushLogService wechatPushService;

    @Resource
    private WorkflowApprovalService workflowApprovalService;

    /**
     * 工作流完成 （终审通过 / 任一步拒绝）
     * 使用 @TransactionalEventListener 监听工作流完成事件，而非 @EventListener ，确保在事务发布者 发布事务提交后才执行
     *
     * Propagation.REQUIRES_NEW ：RequiresNew 创建一个新的事务，如果当前存在事务，则把当前事务挂起
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class) // 确保事务提交后才执行
    public void onWorkflowComplete(WorkflowCompleteEvent event) {
        // 1. 获取工作流实例
        WorkflowInstance instance = event.getInstance();

        // 2. 查看状态
        boolean approved = event.isApproved();

        // 3. 更新资源审核状态
        String bizType = instance.getBizType();
        ResourceTypeEnum typeEnum = ResourceTypeEnum.getByValue(bizType);

        // 新增：跨空间共享审批，走独立分支，不进入下面的资源类型 switch
        if ("resource_share".equals(bizType)) {
            resourceSpaceApplyService.onShareAuditResult(instance.getBizId(), approved);
            return;
        }

        switch (typeEnum) {
            case PICTURE -> pictureService.onShareAuditResult(instance.getBizId(), approved, instance.getPrevVisibility());
            case DOCUMENT -> documentService.onShareAuditResult(instance.getBizId(), approved, instance.getPrevVisibility());
            case VIDEO -> videoService.onShareAuditResult(instance.getBizId(), approved, instance.getPrevVisibility());
            default -> log.warn("未知的资源类型: {}", bizType);
        }

        // 4. 发送通知
        ResourceInfo resourceInfo = resourceRouter.getResourceInfo(instance.getBizType(), instance.getBizId());
        if (resourceInfo != null) {
            //notificationService.sendAuditResultNotification(instance.getApplicantId(), resourceInfo, approved);
        }
        log.info("审核工作流完成: bizType={}, bizId={}, approved={}",
                instance.getBizType(), instance.getBizId(), approved);

        // 🆕 微信推送（异步、不阻塞、不抛异常）
        ResourceInfo info = resourceRouter.getResourceInfo(instance.getBizType(), instance.getBizId());
        if (info != null) {
            AuditResultPushDTO auditResultPushDTO = new AuditResultPushDTO();
            auditResultPushDTO.setReceiverUserId(instance.getApplicantId());
            auditResultPushDTO.setResourceTitle(info.getTitle());
            auditResultPushDTO.setResourceType(instance.getBizType());
            auditResultPushDTO.setResourceId(instance.getBizId());
            auditResultPushDTO.setApproved(approved);
            auditResultPushDTO.setRejectReason(approved ? null : getRejectComment(instance.getId()));
            auditResultPushDTO.setWorkflowInstanceId(instance.getId());
            wechatPushService.pushAuditResult(auditResultPushDTO);
            log.info("微信推送审核结果: {}", auditResultPushDTO);
        }
    }

    /**
     * 工作流 取消 / 撤销
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class) // 确保事务提交后才执行
    public void onWorkflowCancel(WorkflowCancelledEvent event) {
        // 1. 获取工作流实例
        WorkflowInstance instance = event.getInstance();
        String bizType = instance.getBizType();

        // 跨空间共享取消：驳回 = status → rejected
        if ("resource_share".equals(bizType)) {
            resourceSpaceApplyService.onShareAuditResult(instance.getBizId(), false);
            return;
        }

        ResourceTypeEnum typeEnum = ResourceTypeEnum.getByValue(bizType);
        switch (typeEnum) {
            case PICTURE -> pictureService.onShareCancelled(instance.getBizId(), instance.getPrevVisibility());
            case DOCUMENT -> documentService.onShareCancelled(instance.getBizId(), instance.getPrevVisibility());
            case VIDEO -> videoService.onShareCancelled(instance.getBizId(), instance.getPrevVisibility());
            default -> log.warn("未知的资源类型: {}", bizType);
        }

        // 2. 发送通知
        ResourceInfo resourceInfo = resourceRouter.getResourceInfo(instance.getBizType(), instance.getBizId());
        if (resourceInfo != null) {
            //notificationService.sendAuditResultNotification(instance.getApplicantId(), resourceInfo, approved);
        }
        log.info("审核工作流撤销/取消: bizType={}, bizId={}",
                instance.getBizType(), instance.getBizId());
        // 🆕 微信推送
        ResourceInfo info = resourceRouter.getResourceInfo(instance.getBizType(), instance.getBizId());
        if (info != null) {
            wechatPushService.pushCancelNotification(new CancelPushDTO()
                    .setReceiverUserId(instance.getApplicantId())
                    .setResourceTitle(info.getTitle())
                    .setResourceType(instance.getBizType())
                    .setResourceId(info.getId())
                    .setWorkflowInstanceId(instance.getId()));
        }
    }

    // 🆕 辅助方法：取拒绝原因
    private String getRejectComment(Long instanceId) {
        return workflowApprovalService.list(new LambdaQueryWrapper<WorkflowApproval>()
                        .eq(WorkflowApproval::getInstanceId, instanceId)
                        .eq(WorkflowApproval::getAction, WorkFlowActionTypeEnum.REJECT.getValue())
                        .orderByDesc(WorkflowApproval::getCreateTime)
                        .last("LIMIT 1"))
                .stream().findFirst()
                .map(WorkflowApproval::getComment)
                .orElse(null);
    }

//    // ── 工作流步骤推进（中间步骤通过，通知下一步审批人）──
//    @Async("notificationExecutor")
//    @EventListener
//    public void onWorkflowStepAdvanced(WorkflowStepAdvancedEvent event) {
//        try {
//            WorkflowInstance instance = event.getInstance();
//            ResourceInfo info = resourceRouter.getResourceInfo(
//                    instance.getBizType(), instance.getBizId());
//            if (info == null) return;
//
//            // todo 通知申请人：进度更新
//            // notificationService.sendStepAdvancedNotification(instance.getApplicantId(), info, event.getNextStep().getName());
//        } catch (Exception e) {
//            log.error("步骤推进通知失败，降级: instanceId={}", event.getInstance().getId(), e);
//        }
//    }
//
//    // ── todo 工作流通知事件（通知当前步骤的审批人）──
//    @Async("notificationExecutor")
//    @EventListener
//    public void onWorkflowNotify(WorkflowNotifyEvent event) {
//        try {
//            // notificationService.sendApproverNotification(event.getInstance(), event.getStep());
//        } catch (Exception e) {
//            log.error("审批人通知失败，降级: instanceId={}", event.getInstance().getId(), e);
//        }
//    }

}