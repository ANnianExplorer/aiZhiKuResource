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
 * AI 审核主记录
 * @TableName ai_audit_record
 */
@TableName(value ="ai_audit_record")
@Data
public class AiAuditRecord implements Serializable {
    /**
     * ID
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * picture/document/video
     */
    private String bizType;

    /**
     * 资源 ID
     */
    private Long bizId;

    /**
     * 空间 ID（公共库为 NULL）
     */
    private Long spaceId;

    /**
     * 资源属主
     */
    private Long userId;

    /**
     * upload/share_apply/report_recheck
     */
    private String auditPhase;

    /**
     * 工作流实例 ID（share_apply 每次申请唯一 → 审核历史幂等键；upload 等无实例路径为 NULL）
     */
    private Long workflowInstanceId;

    /**
     * auto_approve/auto_reject/escalate
     */
    private String finalVerdict;

    /**
     * 平均置信度 0~1
     */
    private BigDecimal avgConfidence;

    /**
     * 风险点列表
     */
    private Object riskPoints;  // JSON 字符串（MyBatis-Plus 无 JSON 自动映射时存 String，配合 Jackson 序列

    /**
     * AI 预审报告，回填 workflow_instance.aiAuditSummary
     */
    private String aiSummary;

    /**
     * 审核状态：completed/failed
     */
    private String status;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}