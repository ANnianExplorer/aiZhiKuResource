package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.ai.audit.AuditDecisionService;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditAgentResult;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditContext;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditDecision;
import com.yzh.aizhikuresourcebackend.domain.entity.AiAuditAgentResult;
import com.yzh.aizhikuresourcebackend.domain.entity.AiAuditRecord;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditFinalVerdictEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditSuggestionEnum;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.AiAuditRecordMapper;
import com.yzh.aizhikuresourcebackend.service.AiAuditAgentResultService;
import com.yzh.aizhikuresourcebackend.service.AiAuditRecordService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * @author yzh
 * @description 针对表【ai_audit_record(AI 审核主记录)】的数据库操作Service实现
 * @createDate 2026-08-05 13:06:14
 */
@Service
@Slf4j
public class AiAuditRecordServiceImpl extends ServiceImpl<AiAuditRecordMapper, AiAuditRecord>
        implements AiAuditRecordService {

    // 决策 Agent 固定明细行名（子表 agentName 约定含 decision）
    private static final String DECISION_AGENT_NAME = "decision";

    @Resource
    private AiAuditAgentResultService aiAuditAgentResultService;

    /**
     * 保存一次审核（主记录 + Agent 明细），幂等：同 (bizType,bizId,phase) 已存在则跳过
     *
     * @param context  上下文
     * @param results  子任务结果（3 子 Agent，决策 Agent 不在此列表）
     * @param decision 决策结果
     * @param status   主记录状态：completed（正常路径）/ failed（escalateOnError 异常兜底）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveAudit(AuditContext context, List<AuditAgentResult> results, AuditDecision decision, String status) {
        // 幂等：同 (bizType, bizId, auditPhase) 已有记录则跳过。
        // 主防线是 MultiAgentAuditOrchestrator 入口的 Redisson 锁（aiZhiKu:ai:audit:lock:{type}:{id}），
        // 这里是兜底——share_reapply 允许同一资源多次审核，靠 auditPhase 区分，不依赖唯一约束。
        AiAuditRecord existing = lambdaQuery()
                .select(AiAuditRecord::getId)
                .eq(AiAuditRecord::getBizType, context.getBizType())
                .eq(AiAuditRecord::getBizId, context.getBizId())
                .eq(context.getAuditPhase() != null, AiAuditRecord::getAuditPhase, context.getAuditPhase())
                .last("LIMIT 1")
                .one();
        if (existing != null) {
            log.info("[aiAudit] 重复审核记录已存在，跳过持久化: bizType={}, bizId={}, phase={}",
                    context.getBizType(), context.getBizId(), context.getAuditPhase());
            return;
        }

        // 1. 主记录（一行 = 一次审核）
        AiAuditRecord record = new AiAuditRecord();
        record.setBizType(context.getBizType());
        record.setBizId(context.getBizId());
        record.setSpaceId(context.getSpaceId());
        record.setUserId(context.getUserId());
        record.setAuditPhase(context.getAuditPhase());
        record.setFinalVerdict(decision.getFinalVerdict());
        record.setAvgConfidence(avgConfidence(results));   // 子 Agent 均值，决策 Agent 不参与
        record.setRiskPoints(decision.getRiskPoints() == null ? null : JSONUtil.toJsonStr(decision.getRiskPoints()));
        record.setAiSummary(AuditDecisionService.buildAiSummary(decision, results));  // 与回填 workflow 的摘要一致
        record.setStatus(status);
        boolean save = this.save(record);
        ThrowUtils.throwIf(!save, ErrorCode.SYSTEM_ERROR, "保存审核记录失败");

        // 2. 明细：3 子 Agent 各一行 + 决策 Agent 一行
        List<AiAuditAgentResult> details = new ArrayList<>(results.size() + 1);
        for (AuditAgentResult r : results) {
            details.add(buildDetail(record.getId(), r.getAgentName(), r.getSuggestion(), r.getScore(),
                    r.getConfidence(), r.getReason(), r.getMetadata(), r.isFailed() ? 1 : 0));
        }
        // 决策行 suggestion 按最终裁决映射（子表字段 VARCHAR(10) 放不下 auto_approve）：
        // auto_approve→pass / auto_reject→block / escalate→review
        details.add(buildDetail(record.getId(), DECISION_AGENT_NAME,
                mapVerdictToSuggestion(decision.getFinalVerdict()), null, decision.getConfidence(),
                decision.getReason(), decision.getRiskPoints() == null ? null : JSONUtil.toJsonStr(decision.getRiskPoints()), 0));
        aiAuditAgentResultService.saveBatch(details);
        log.info("[aiAudit] 审核记录已持久化: bizType={}, bizId={}, phase={}, verdict={}, detailRows={}",
                context.getBizType(), context.getBizId(), context.getAuditPhase(),
                decision.getFinalVerdict(), details.size());
    }

    /**
     * 查询某资源的最近一次 AI 审核（管理端用）
     *
     * @param bizType 业务类型
     * @param bizId   业务ID
     */
    @Override
    public AuditDecision findLatest(String bizType, Long bizId) {
        AiAuditRecord record = lambdaQuery()
                .eq(AiAuditRecord::getBizType, bizType)
                .eq(AiAuditRecord::getBizId, bizId)
                .orderByDesc(AiAuditRecord::getId)   // ASSIGN_ID 雪花 ID 单调递增，比 createTime 可靠
                .last("LIMIT 1")
                .one();
        if (record == null) {
            return null;
        }
        AuditDecision decision = new AuditDecision();
        decision.setFinalVerdict(record.getFinalVerdict());
        decision.setConfidence(record.getAvgConfidence() == null ? null : record.getAvgConfidence().doubleValue());
        decision.setReason(record.getAiSummary());
        if (record.getRiskPoints() != null) {
            decision.setRiskPoints(JSONUtil.toList(record.getRiskPoints().toString(), String.class));
        }
        return decision;
    }

    /**
     * 子 Agent 置信度均值（决策 Agent 不参与）；无有效值返回 null
     */
    private BigDecimal avgConfidence(List<AuditAgentResult> results) {
        if (results == null || results.isEmpty()) {
            return null;
        }
        double sum = 0;
        int n = 0;
        for (AuditAgentResult r : results) {
            if (r.getConfidence() != null) {
                sum += r.getConfidence();
                n++;
            }
        }
        if (n == 0) {
            return null;
        }
        return BigDecimal.valueOf(sum / n).setScale(3, RoundingMode.HALF_UP);
    }

    /**
     * 构建明细行
     *
     * @param failed 1=Agent 降级兜底结果（超时/异常/解析失败），0=真实 LLM 结论
     */
    private AiAuditAgentResult buildDetail(Long recordId, String agentName, String suggestion, Double score,
                                           Double confidence, String reason, String metadata, Integer failed) {
        AiAuditAgentResult detail = new AiAuditAgentResult();
        detail.setRecordId(recordId);
        detail.setAgentName(agentName);
        detail.setSuggestion(suggestion);
        detail.setScore(score == null ? null : BigDecimal.valueOf(score).setScale(3, RoundingMode.HALF_UP));
        detail.setConfidence(confidence == null ? null : BigDecimal.valueOf(confidence).setScale(3, RoundingMode.HALF_UP));
        detail.setReason(reason);
        detail.setMetadata(metadata);
        detail.setFailed(failed);
        return detail;
    }

    /**
     * 将最终判断映射为子表的建议值
     * finalVerdict → 子表 suggestion 取值（auto_approve→pass / auto_reject→block / escalate→review）
     */
    private String mapVerdictToSuggestion(String finalVerdict) {
        if (AiAuditFinalVerdictEnum.AUTO_APPROVE.getValue().equals(finalVerdict)) {
            return AiAuditSuggestionEnum.PASS.getValue();
        }
        if (AiAuditFinalVerdictEnum.AUTO_REJECT.getValue().equals(finalVerdict)) {
            return AiAuditSuggestionEnum.BLOCK.getValue();
        }
        return AiAuditSuggestionEnum.REVIEW.getValue();
    }
}
