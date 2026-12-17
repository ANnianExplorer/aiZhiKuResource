package com.yzh.aizhikuresourcebackend.ai.audit;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.constant.ContentSafetyConstant;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.AuditResultPushDTO;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.PendingApprovalPushDTO;
import com.yzh.aizhikuresourcebackend.domain.entity.AiAuditRecord;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationLog;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditFinalVerdictEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditPhaseEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.ContentViolationActionEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.ImsLabelEnum;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditContext;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.mapper.VideoMapper;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.mapper.AiAuditRecordMapper;
import com.yzh.aizhikuresourcebackend.service.ContentViolationLogService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.WechatPushLogService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Review 级违规 Layer 2 复核调度器（review-queue 消费端落地，2026-08-07 决策 B）
 *
 * <p>IMS Review 级（疑似违规）不再入 Redis 队列（冗余且可能丢失），改由本调度器定时扫描
 * content_violation_log（riskLevel=review）触发 Layer 2 多 Agent 深度复核：
 * <ul>
 *     <li><b>触发阶段</b>：recheckStatus 为空/pending → processing（条件更新占坑，防并发双触发）→
 *         auditAsync 触发复核（phase=ims_review）</li>
 *     <li><b>闭环阶段</b>：processing 超过 30 分钟（updateTime 判断，auditAsync 异步结果此时已落定）→
 *         查 ai_audit_record（phase=ims_review 最新）按 finalVerdict 闭环：
 *         auto_reject → rejectResource（与 Block 同款处置）+ handledAction 升级 reject_mark + 推用户；
 *         escalate → 推系统管理员人工确认；auto_approve → 虚惊忽略留档；
 *         无结果（审核链路异常未落库）→ 恢复 pending 下轮重试</li>
 * </ul>
 * 多实例安全：@DistributedScheduledLock（集群唯一执行）；同资源重复审核由 auditAsync 内部
 * Redisson 锁（bizType+bizId）+ ai_audit_record 幂等键兜底。
 *
 * @author yzh
 * @since 2026/8/7
 */
@Component
@Slf4j
public class ContentViolationRecheckScheduler {
    @Resource
    private VideoMapper videoMapper;

    @Resource
    private FileAccessService fileAccessService;


    /** 复核状态：待复核 / 复核中 / 已复核 */
    private static final String RECHECK_PENDING = "pending";
    private static final String RECHECK_PROCESSING = "processing";
    private static final String RECHECK_DONE = "done";

    /** 每轮最多触发/闭环条数（保护：一轮不吃太多资源，下轮继续） */
    private static final int BATCH_SIZE = 10;

    /** processing 超时判定：auditAsync 异步 30 分钟内必落库（子 Agent 超时降级也走 execute/escalateOnError 落库） */
    private static final long PROCESSING_TIMEOUT_MS = 30 * 60 * 1000L;

    @Resource
    private ContentViolationLogService contentViolationLogService;

    @Resource
    private MultiAgentAuditOrchestrator multiAgentAuditOrchestrator;

    @Resource
    private WechatPushLogService wechatPushService;

    @Resource
    private UserService userService;

    @Resource
    private ResourceRouter resourceRouter;

    @Resource
    private AiAuditRecordMapper aiAuditRecordMapper;

    /**
     * 每 5 分钟一轮：触发新 Review 级复核 + 闭环上一轮已完成的复核（@DistributedScheduledLock 集群唯一）
     */
    @Scheduled(fixedDelay = 5 * 60 * 1000L, initialDelay = 60_000)
    @DistributedScheduledLock(key = "contentViolationRecheck", leaseSeconds = 240)
    public void recheckReviewLevel() {
        triggerRecheck();
        finalizeStuckRecheck();
    }

    /**
     * 阶段一：pending → processing（条件更新占坑）→ 触发 Layer 2 复核
     */
    private void triggerRecheck() {
        List<ContentViolationLog> pending = contentViolationLogService.list(new LambdaQueryWrapper<ContentViolationLog>()
                .eq(ContentViolationLog::getRiskLevel, ContentSafetyConstant.LEVEL_REVIEW)
                .eq(ContentViolationLog::getHandledAction, ContentViolationActionEnum.NOTIFY_ONLY.getValue())
                .and(w -> w.isNull(ContentViolationLog::getRecheckStatus)
                        .or().eq(ContentViolationLog::getRecheckStatus, RECHECK_PENDING))
                .orderByAsc(ContentViolationLog::getHandledAt)
                .last("LIMIT " + BATCH_SIZE));
        if (pending.isEmpty()) {
            return;
        }
        int triggered = 0;
        for (ContentViolationLog violationLog : pending) {
            // 条件更新占坑（recheckStatus 仍为空/pending 才更新成功；0 行 = 其他实例已处理）
            boolean claimed = contentViolationLogService.update(new LambdaUpdateWrapper<ContentViolationLog>()
                    .eq(ContentViolationLog::getId, violationLog.getId())
                    .and(w -> w.isNull(ContentViolationLog::getRecheckStatus)
                            .or().eq(ContentViolationLog::getRecheckStatus, RECHECK_PENDING))
                    .set(ContentViolationLog::getRecheckStatus, RECHECK_PROCESSING));
            if (!claimed) {
                continue;
            }
            try {
                // ⚠️ auditAsync 必须外部 Bean 调用（@Async 走 Spring 代理），此处为独立 Bean 注入 ✓
                multiAgentAuditOrchestrator.auditAsync(violationLog.getTargetType(), violationLog.getTargetId(), buildAuditContext(violationLog));
                triggered++;
            } catch (Exception e) {
                // 触发失败：恢复 pending，下轮重试（不丢单）
                log.warn("[Layer0-recheck] 复核触发失败，恢复 pending 重试: logId={}, target={}#{}, err={}",
                        violationLog.getId(), violationLog.getTargetType(), violationLog.getTargetId(), e.getMessage());
                contentViolationLogService.update(new LambdaUpdateWrapper<ContentViolationLog>()
                        .eq(ContentViolationLog::getId, violationLog.getId())
                        .set(ContentViolationLog::getRecheckStatus, RECHECK_PENDING));
            }
        }
        log.info("[Layer0-recheck] 触发 Layer 2 复核 {} 条（本轮扫描 {} 条）", triggered, pending.size());
    }

    /**
     * 阶段二：processing 超时（≥30 分钟，异步结果已落定）→ 查 ai_audit_record 按最终裁决闭环
     */
    private void finalizeStuckRecheck() {
        Date timeoutBefore = new Date(System.currentTimeMillis() - PROCESSING_TIMEOUT_MS);
        List<ContentViolationLog> stuck = contentViolationLogService.list(new LambdaQueryWrapper<ContentViolationLog>()
                .eq(ContentViolationLog::getRecheckStatus, RECHECK_PROCESSING)
                .lt(ContentViolationLog::getUpdateTime, timeoutBefore)
                .orderByAsc(ContentViolationLog::getUpdateTime)
                .last("LIMIT " + BATCH_SIZE));
        for (ContentViolationLog violationLog : stuck) {
            AiAuditRecord record = aiAuditRecordMapper.selectOne(new LambdaQueryWrapper<AiAuditRecord>()
                    .eq(AiAuditRecord::getBizType, violationLog.getTargetType())
                    .eq(AiAuditRecord::getBizId, violationLog.getTargetId())
                    .eq(AiAuditRecord::getAuditPhase, AiAuditPhaseEnum.IMS_REVIEW.getValue())
                    .orderByDesc(AiAuditRecord::getId)
                    .last("LIMIT 1"));
            if (record == null) {
                // 复核未落库（审核链路异常）→ 恢复 pending 重试
                log.warn("[Layer0-recheck] 复核无结果（审核链路异常），恢复 pending: logId={}, target={}#{}",
                        violationLog.getId(), violationLog.getTargetType(), violationLog.getTargetId());
                contentViolationLogService.update(new LambdaUpdateWrapper<ContentViolationLog>()
                        .eq(ContentViolationLog::getId, violationLog.getId())
                        .set(ContentViolationLog::getRecheckStatus, RECHECK_PENDING));
                continue;
            }
            finalizeByVerdict(violationLog, record.getFinalVerdict());
        }
    }

    /**
     * 按最终裁决闭环（幂等：recheckStatus 条件更新，已 done 的记录不会重复处理）
     */
    private void finalizeByVerdict(ContentViolationLog violationLog, String finalVerdict) {
        if (AiAuditFinalVerdictEnum.AUTO_REJECT.getValue().equals(finalVerdict)) {
            // AI 确认违规 → 与 Block 级同款闭环：rejectResource 标记审核不通过 + handledAction 升级 reject_mark + 推用户
            resourceRouter.rejectResource(violationLog.getTargetType(), violationLog.getTargetId(),
                    "内容安全 AI 复核未通过（IMS: " + String.join(", ", resolveChineseLabels(violationLog)) + "）");
            contentViolationLogService.update(new LambdaUpdateWrapper<ContentViolationLog>()
                    .eq(ContentViolationLog::getId, violationLog.getId())
                    .set(ContentViolationLog::getHandledAction, ContentViolationActionEnum.REJECT_MARK.getValue())
                    .set(ContentViolationLog::getRecheckStatus, RECHECK_DONE));
            pushRejectToUser(violationLog);
            log.info("[Layer0-recheck] 复核确认违规，已标记审核不通过: logId={}, target={}#{}",
                    violationLog.getId(), violationLog.getTargetType(), violationLog.getTargetId());
        } else if (AiAuditFinalVerdictEnum.ESCALATE.getValue().equals(finalVerdict)) {
            // AI 不确定 → 通知系统管理员人工确认（违规日志页可查看 IMS 明细后处置）
            contentViolationLogService.update(new LambdaUpdateWrapper<ContentViolationLog>()
                    .eq(ContentViolationLog::getId, violationLog.getId())
                    .set(ContentViolationLog::getRecheckStatus, RECHECK_DONE));
            pushEscalateToAdmins(violationLog);
        } else {
            // auto_approve：虚惊一场，忽略留档（审核记录已在 ai_audit_record 可见）
            contentViolationLogService.update(new LambdaUpdateWrapper<ContentViolationLog>()
                    .eq(ContentViolationLog::getId, violationLog.getId())
                    .set(ContentViolationLog::getRecheckStatus, RECHECK_DONE));
            log.info("[Layer0-recheck] 复核通过（IMS 疑似为虚惊）: logId={}, target={}#{}",
                    violationLog.getId(), violationLog.getTargetType(), violationLog.getTargetId());
        }
    }

    /**
     * 构建 Layer 2 审核上下文（phase=ims_review，与共享审批链路同模式——resourceUrl 用已路由的访问 URL）
     */
    private AuditContext buildAuditContext(ContentViolationLog violationLog) {
        AuditContext ctx = new AuditContext();
        ctx.setBizType(violationLog.getTargetType());
        ctx.setBizId(violationLog.getTargetId());
        ctx.setSpaceId(violationLog.getSpaceId());
        ctx.setUserId(violationLog.getUserId());
        ctx.setAuditPhase(AiAuditPhaseEnum.IMS_REVIEW.getValue());
        ResourceInfo info = resourceRouter.getResourceInfo(violationLog.getTargetType(), violationLog.getTargetId());
        if (info != null) {
            // thumbnail 已按可见性路由为访问 URL（公开→CDN / 私有→预签名），对齐 ReviewWorkflowBridge 模式
            ctx.setResourceUrl(info.getThumbnail());
            ctx.setTitle(info.getTitle());
            ctx.setDescription(info.getDescription());
            ctx.setCategoryName(info.getCategoryName());
            ctx.setTags(info.getTags());
        }
        if (ResourceTypeEnum.VIDEO.getValue().equals(violationLog.getTargetType())) {
            var video = videoMapper.selectById(violationLog.getTargetId());
            if (video != null) {
                List<String> frames = fileAccessService.resolveVideoFrames(video, null, false);
                if (!frames.isEmpty()) ctx.setResourceUrl(frames.get(0));
                ctx.setExtraFrameUrls(frames);
            }
        }
        return ctx;
    }

    /**
     * 解析日志违规标签为中文（JSON 数组 → 翻译；空时降级通用文案）
     */
    private List<String> resolveChineseLabels(ContentViolationLog violationLog) {
        if (violationLog.getRiskLabels() == null) {
            return new ArrayList<>();
        }
        try {
            return ImsLabelEnum.translateAll(JSONUtil.toList(violationLog.getRiskLabels().toString(), String.class));
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /**
     * 复核确认违规 → 推送用户（与 Block 级违规通知同款）
     */
    private void pushRejectToUser(ContentViolationLog violationLog) {
        try {
            ResourceInfo info = resourceRouter.getResourceInfo(violationLog.getTargetType(), violationLog.getTargetId());
            if (info == null || info.getAuthorId() == null) {
                log.warn("[Layer0-recheck] 无法推送复核违规通知（资源属主缺失）: logId={}", violationLog.getId());
                return;
            }
            wechatPushService.pushAuditResult(new AuditResultPushDTO()
                    .setReceiverUserId(info.getAuthorId())
                    .setResourceTitle(info.getTitle())
                    .setResourceType(violationLog.getTargetType())
                    .setResourceId(violationLog.getTargetId())
                    .setApproved(false)
                    .setRejectReason(String.join(", ", resolveChineseLabels(violationLog)))
                    .setWorkflowInstanceId(violationLog.getId()));
        } catch (Exception e) {
            // 推送失败不影响复核闭环（@Async 内部也有降级，这里双保险）
            log.error("[Layer0-recheck] 复核违规推送异常（不影响处置）: logId={}", violationLog.getId(), e);
        }
    }

    /**
     * 复核不确定 → 推送全部系统管理员人工确认（pushPendingApproval 语义为"待审批提醒"，复用）
     */
    private void pushEscalateToAdmins(ContentViolationLog violationLog) {
        try {
            List<User> admins = userService.lambdaQuery()
                    .eq(User::getUserRole, UserConstant.ADMIN_ROLE)
                    .list();
            if (CollectionUtils.isEmpty(admins)) {
                log.warn("[Layer0-recheck] 无系统管理员可通知，跳过转人工推送: logId={}", violationLog.getId());
                return;
            }
            ResourceInfo info = resourceRouter.getResourceInfo(violationLog.getTargetType(), violationLog.getTargetId());
            String title = info == null ? null : info.getTitle();
            for (User admin : admins) {
                wechatPushService.pushPendingApproval(new PendingApprovalPushDTO()
                        .setReceiverUserId(admin.getId())
                        .setResourceTitle(title)
                        .setResourceType(violationLog.getTargetType())
                        .setStepName("IMS 疑似违规 AI 复核不确定，待人工确认")
                        .setWorkflowInstanceId(violationLog.getId()));
            }
            log.info("[Layer0-recheck] 转人工推送完成: logId={}, adminCount={}", violationLog.getId(), admins.size());
        } catch (Exception e) {
            log.error("[Layer0-recheck] 转人工推送异常（不影响闭环）: logId={}", violationLog.getId(), e);
        }
    }
}
