package com.yzh.aizhikuresourcebackend.ai.audit.model;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 决策 Agent 输出（LLM 结构化输出类型）
 *
 * @author yzh
 * @since 2026/8/5
 */
@Data
public class AuditDecision implements Serializable {

    private String finalVerdict;       // auto_approve / auto_reject / escalate

    private Double confidence;         // 0~1

    private String reason;             // 给人工审核员的摘要

    private List<String> riskPoints;

    private static final long serialVersionUID = 1L;
}