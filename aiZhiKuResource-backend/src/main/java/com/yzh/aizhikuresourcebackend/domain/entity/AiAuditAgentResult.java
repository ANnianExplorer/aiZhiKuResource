package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * AI 审核 Agent 维度明细
 * @TableName ai_audit_agent_result
 */
@TableName(value ="ai_audit_agent_result")
@Data
public class AiAuditAgentResult implements Serializable {
    /**
     * ID
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * FK → ai_audit_record.id
     */
    private Long recordId;

    /**
     * content_safety/semantic/meta_info/decision
     */
    private String agentName;

    /**
     * pass/review/block
     */
    private String suggestion;

    /**
     * 0 ~ 1 分
     */
    private BigDecimal score;

    /**
     * 置信度 0~1
     */
    private BigDecimal confidence;

    /**
     * 标记：Agent 调用失败（超时/异常/解析失败）降级生成
     */
    private Integer failed;

    /**
     * 判定理由
     */
    private String reason;

    /**
     * 原始证据
     */
    private Object metadata;

    /**
     * 创建时间
     */
    private Date createTime;


    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}