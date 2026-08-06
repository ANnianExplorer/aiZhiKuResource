package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditAgentResult;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditContext;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditDecision;
import com.yzh.aizhikuresourcebackend.domain.entity.AiAuditRecord;

import java.util.List;

/**
 * @author yzh
 * @description 针对表【ai_audit_record(AI 审核主记录)】的数据库操作Service
 * @createDate 2026-08-05 13:06:14
 */
public interface AiAuditRecordService extends IService<AiAuditRecord> {

    /**
     * 保存一次审核（主记录 + Agent 明细），幂等：同 (bizType,bizId,phase) 已存在则跳过
     *
     * @param context  上下文
     * @param results  子任务结果（3 子 Agent）
     * @param decision 决策结果
     * @param status   主记录状态：completed（正常路径）/ failed（异常兜底）
     */
    void saveAudit(AuditContext context, List<AuditAgentResult> results, AuditDecision decision, String status);

    /**
     * 查询某资源的最近一次 AI 审核（管理端用）
     *
     * @param bizType 业务类型
     * @param bizId   业务ID
     */
    AuditDecision findLatest(String bizType, Long bizId);

}
