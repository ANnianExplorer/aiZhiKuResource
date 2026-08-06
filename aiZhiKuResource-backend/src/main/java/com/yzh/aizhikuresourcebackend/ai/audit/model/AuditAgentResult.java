package com.yzh.aizhikuresourcebackend.ai.audit.model;

import lombok.Data;

import java.io.Serializable;

/**
 * 单个 Agent 的审核结论
 *
 * @author yzh
 * @since 2026/8/5
 */
@Data
public class AuditAgentResult implements Serializable {

    private String agentName;          // content_safety / semantic / meta_info / decision

    private String suggestion;         // pass / review / block

    private Double score;             // 0~1

    private Double confidence;         // 0~1

    private String reason;

    private String metadata;           // JSON 原始证据

    /**
     * 标记：Agent 调用失败（超时/异常/解析失败）降级生成
     */
    private boolean failed = false;

    private static final long serialVersionUID = 1L;
}