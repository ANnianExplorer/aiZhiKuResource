package com.yzh.aizhikuresourcebackend.ai.audit;

import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditAgentResult;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditContext;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditDecision;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditFinalVerdictEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditPhaseEnum;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.service.AiAuditRecordService;
import com.yzh.aizhikuresourcebackend.service.WorkflowService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * AI 审核 Java 执行层（确定性保底）
 * <p>
 * 职责：阈值复核（auto_approve/auto_reject 置信度 < 0.9 强制 escalate）→ 分流执行 → 持久化。
 * 不信任 LLM 的裁决值，Java 层永远有权改判 escalate。
 * <p>
 *
 * @author yzh
 * @since 2026/8/5
 */
@Service
@Slf4j
public class AuditDecisionService {

    // 阈值（auto_approve/auto_reject 置信度 < 0.9 强制 escalate）
    @Value("${aizhiku.ai.audit.auto-approve-threshold}")
    private double autoApproveThreshold;
    // 轮询最大尝试次数（防止死锁）
    public static final int SPIN_MAX_ATTEMPTS = 15;

    // 轮询间隔（毫秒）
    public static final long SPIN_INTERVAL_MS = 200L;

    // 审核记录主表状态
    private static final String STATUS_COMPLETED = "completed";
    private static final String STATUS_FAILED = "failed";

    @Resource
    private WorkflowService workflowService;

    @Resource
    private AiAuditRecordService aiAuditRecordService;

    @Resource
    private ResourceRouter resourceRouter;

    /**
     * 阈值保底规则（纯静态，便于单测）
     */
    public static boolean needsEscalation(AuditDecision decision, double threshold) {
        String v = decision.getFinalVerdict();
        if (AiAuditFinalVerdictEnum.ESCALATE.getValue().equals(v)) {
            return false;
        }
        return decision.getConfidence() == null || decision.getConfidence() < threshold;
    }

    /**
     * Java 层执行裁决（确定性保底）
     * 阈值保底 → 自旋等待工作流实例 → 走工作流引擎 approve/reject/updateAiSummary → 持久化
     *
     * @param bizType    业务类型 (三类资源：文本、图片、视频)
     * @param bizId      业务 ID
     * @param context    上下文
     * @param subResults 子任务结果
     * @param decision   决策结果
     */
    public void execute(String bizType, Long bizId, AuditContext context, List<AuditAgentResult> subResults, AuditDecision decision) {
        // 1. 先判断置信度，阈值保底
        if (needsEscalation(decision, autoApproveThreshold)) {
            log.info("[aiAudit] 置信度 {} 低于阈值，强制转人工: bizType={}, bizId={}",
                    decision.getConfidence(), bizType, bizId);
            decision.setFinalVerdict(AiAuditFinalVerdictEnum.ESCALATE.getValue());
        }
        // 自旋等待 workflow_instance 就绪
        // 时序：ReviewWorkflowBridge.bridgeAfterCommit 与 AI 审核同时启动
        //   - Bridge 在 AFTER_COMMIT 事件里创建实例（通常 < 100ms）
        //   - AI 审核跑 3 子 Agent × ~5-15s + 决策 Agent ~1-3s
        //   - 因此 AI 决策完成时 pending 实例 99.99% 已存在；3s 自旋兜底极端场景

        // 2. 获取工作流实例 ID
        Long instanceId = spinWaitForInstance(bizType, bizId);
        if (instanceId == null) {
            log.warn("[Audit] pending 工作流实例未在 3s 内出现，AI 摘要仅存审核表: bizType={}, bizId={}", bizType, bizId);
            aiAuditRecordService.saveAudit(context, subResults, decision, STATUS_COMPLETED);
            return;
        }
        // 方案 C（2026-08-07）：实例 ID 作为审核历史幂等键（每次申请一条记录，同次触发防重复）
        context.setWorkflowInstanceId(instanceId);
        // 获取 AI 预审报告
        String aiSummary = buildAiSummary(decision, subResults);
        // 3. 根据裁决值，执行不同操作
        AiAuditFinalVerdictEnum finalVerdictEnum = AiAuditFinalVerdictEnum.getByValue(decision.getFinalVerdict());
        if (finalVerdictEnum == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "AI 审核裁决值异常: bizType=" + bizType + ", bizId=" + bizId + ", finalVerdict=" + decision.getFinalVerdict());
        }
        try {
            switch (finalVerdictEnum) {
                case AUTO_APPROVE:
                    // 先回填 AI 预审报告再裁决：updateAiSummary 条件要求实例仍 pending，approve 置终态后无法写入
                    // → auto 路径也要在 workflow_instance 留审计摘要（管理端统一可从实例取 AI 报告）
                    // ⚠️ 2026-08-07 修复：aiSuggestion 列 VARCHAR(20)，只传短值；reason 全文在 aiAuditSummary（TEXT）
                    workflowService.updateAiSummary(instanceId, "AI 自动通过", aiSummary);
                    // AI 以系统管理员身份 approve → WorkflowCompleteEvent → WorkflowEventListener → 资源 PASS
                    workflowService.approve(instanceId, 1L, true,
                            "AI 自动通过: " + decision.getReason());
                    log.info("[aiAudit] AI 自动通过工作流: instanceId={}, bizType={}, bizId={}, confidence={}", instanceId, bizType, bizId, decision.getConfidence());
                    break;
                case AUTO_REJECT:
                    String rejectReason = decision.getReason()
                            + (decision.getRiskPoints() == null || decision.getRiskPoints().isEmpty() ? ""
                            : "（风险点：" + String.join("、", decision.getRiskPoints()) + "）");
                    // 同 AUTO_APPROVE：先回填摘要再裁决
                    workflowService.updateAiSummary(instanceId, "AI 自动拒绝: " + rejectReason, aiSummary);
                    // AI 以系统管理员身份 reject → WorkflowCompleteEvent → WorkflowEventListener → 资源 REJECT + visibility 回退
                    workflowService.approve(instanceId, 1L, false, "AI 自动拒绝: " + rejectReason);
                    log.info("[aiAudit] AI 自动拒绝工作流: instanceId={}, bizType={}, bizId={}, confidence={}",
                            instanceId, bizType, bizId, decision.getConfidence());
                    break;
                default:
                    // escalate：仅写 aiSuggestion + aiAuditSummary 到 workflow_instance，不 approve/reject
                    // 工作流保持 pending，人工审核看到 AI 建议后手动裁决
                    workflowService.updateAiSummary(instanceId, "AI 建议转人工: " + decision.getReason(), aiSummary);
                    log.info("[aiAudit] AI 建议转人工，已回填 workflow_instance: instanceId={}, bizType={}, bizId={}", instanceId, bizType, bizId);
            }
        } catch (Exception e) {
            // workflowService.approve 可能抛业务异常（如实例已被人工审）→ AI 让位，仅回填 aiSummary
            log.warn("[Audit] AI 走工作流审批失败（可能已被人工处理），降级为只回填摘要: instanceId={}, bizType={}, bizId={}",
                    instanceId, bizType, bizId, e);
            try {
                workflowService.updateAiSummary(instanceId, "AI 建议(降级为仅回填): " + decision.getReason(), aiSummary);
            } catch (Exception ignore) {
                // 二次失败也不阻塞审核记录持久化
                log.error("[Audit] AI 走工作流审批失败，二次回填摘要也失败但不阻塞持久化: instanceId={}, bizType={}, bizId={}",
                        instanceId, bizType, bizId);
            }
        }
        // 3. 持久化（主记录 + 3 子 Agent 明细 + 决策行）
        aiAuditRecordService.saveAudit(context, subResults, decision, STATUS_COMPLETED);
    }

    /**
     * 系统级异常兜底：直接转人工并持久化 failed 记录
     *
     * @param bizType     业务类型
     * @param bizId       业务 ID
     * @param errorDetail 异常信息
     */
    public void escalateOnError(String bizType, Long bizId, Object errorDetail) {
        log.error("[Audit] 系统异常转人工: bizType={}, bizId={}, detail={}", bizType, bizId, errorDetail);
        // 1. 定义 AuditContext，审核上下文
        AuditContext ctx = new AuditContext();
        ctx.setBizType(bizType);
        ctx.setBizId(bizId);
        // 异常路径上下文不完整，补全主表 NOT NULL 字段（auditPhase / userId）
        ctx.setAuditPhase(AiAuditPhaseEnum.SHARE_APPLY.getValue());
        ResourceInfo info = resourceRouter.getResourceInfo(bizType, bizId);
        ctx.setUserId(info == null ? 0L : info.getAuthorId());

        // 2. 定义 AuditDecision，审核决策
        AuditDecision decision = new AuditDecision();
        // 设置决策值为 ESCALATE，转 人工
        decision.setFinalVerdict(AiAuditFinalVerdictEnum.ESCALATE.getValue());
        decision.setReason("AI 审核系统异常: " + errorDetail);
        decision.setConfidence(0d); // 系统异常，置信度为 0

        // 3. 先取 pending 实例（作为审核历史幂等键），再持久化 failed 记录
        Long instanceId = workflowService.findPendingInstance(bizType, bizId);
        ctx.setWorkflowInstanceId(instanceId);

        // 4. 持久化审核记录（子任务结果为空，仅主记录 + 决策行，status=failed）
        aiAuditRecordService.saveAudit(ctx, List.of(), decision, STATUS_FAILED);

        // 5. 尝试回填workflow_instance.aiAuditSummary，若失败则仅记录日志
        if (instanceId != null) {
            try {
                workflowService.updateAiSummary(instanceId, "AI 系统异常，请人工复核", "【AI 审核系统异常】" + errorDetail);
            } catch (Exception ignore) {
                // 极端失败不阻塞
            }
        }
    }

    /**
     * 生成【AI 预审报告】文本（回填 workflow_instance.aiAuditSummary）
     * 纯函数：static 供 AiAuditRecordServiceImpl 复用（避免反向注入循环依赖），保证主表摘要与 workflow 回填一致
     *
     * @param decision 决策结果
     * @param results  子任务结果
     * @return 预审报告文本
     */
    public static String buildAiSummary(AuditDecision decision, List<AuditAgentResult> results) {
        StringBuilder sb = new StringBuilder("【AI 预审报告】\n");
        sb.append("最终裁决: ").append(decision.getFinalVerdict())
                .append("，置信度: ").append(decision.getConfidence()).append("\n");
        sb.append("裁决依据: ").append(decision.getReason()).append("\n");
        for (AuditAgentResult r : results) {
            // ⚠️ 审查修正：score 可能未赋值（降级分支只 set suggestion/confidence/reason/failed）→ Objects.toString 兜底
            sb.append("- ").append(r.getAgentName())
                    .append(": ").append(r.getSuggestion())
                    .append(" (score=").append(Objects.toString(r.getScore(), "N/A"))
                    .append(", confidence=").append(r.getConfidence())
                    .append(")\n  ").append(r.getReason()).append("\n");
        }
        if (decision.getRiskPoints() != null && !decision.getRiskPoints().isEmpty()) {
            sb.append("风险点: ").append(String.join("、", decision.getRiskPoints()));
        }
        return sb.toString();
    }

    /**
     * 自旋等待 pending 工作流实例出现（最长 3s）
     *
     * @param bizType 业务类型
     * @param bizId   业务 ID
     * @return 工作流实例 ID
     */
    private Long spinWaitForInstance(String bizType, Long bizId) {
        for (int i = 0; i < SPIN_MAX_ATTEMPTS; i++) {
            Long id = workflowService.findPendingInstance(bizType, bizId);
            if (id != null) {
                return id;
            }
            try {
                Thread.sleep(SPIN_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }
}