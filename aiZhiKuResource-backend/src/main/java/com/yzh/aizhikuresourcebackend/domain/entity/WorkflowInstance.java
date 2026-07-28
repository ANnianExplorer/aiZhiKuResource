package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 工作流实例表
 *
 * @TableName workflow_instance
 */
@TableName(value = "workflow_instance")
@Data
public class WorkflowInstance implements Serializable {
    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 工作流定义ID
     */
    private Long definitionId;

    /**
     * 业务类型：picture/document/video
     */
    private String bizType;

    /**
     * 业务ID（资源主键）
     */
    private Long bizId;

    /**
     * 申请人ID
     */
    private Long applicantId;

    /**
     * 所属空间ID（用于空间管理员审批时确定空间归属）
     */
    private Long spaceId;

    /**
     * 上一步可见性
     */
    private String prevVisibility;

    /**
     * 当前步骤序号
     */
    private Integer currentStep;

    /**
     * pending / approved / rejected / cancelled
     */
    private String status;

    /**
     * AI最终建议: Pass/Block/Review（NULL=尚未AI审核）
     */
    private String aiSuggestion;

    /**
     * AI各Agent评分明细（JSON格式）
     */
    private String aiAuditSummary;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 是否删除
     */
    @TableLogic
    private Integer isDelete;

    /**
     * 唯一约束改为只约束 `pending` 态，防止"同一资源同时存在多个进行中实例"，
     * 但不限制历史终态记录的重复。MySQL 不直接支持局部唯一索引，
     * 采用生成列方案：新增虚拟列 `pendingKey`，仅当 `status='pending'` 时取值为 `CONCAT(bizType,'-',bizId)`，
     * 否则为 `NULL`（MySQL 里多个 `NULL` 不违反唯一约束），对 `pendingKey` 建唯一索引，替换原来的 `uk_biz_pending`。
     *
     * GENERATED ALWAYS AS 列，禁止 MyBatis-Plus 在 INSERT/UPDATE 中显式设值
     */
    @TableField(exist = false)
    private String pendingKey;

    private static final long serialVersionUID = 1L;
}