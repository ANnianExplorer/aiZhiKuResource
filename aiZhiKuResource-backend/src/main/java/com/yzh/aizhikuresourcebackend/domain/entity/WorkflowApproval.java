package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 工作流审批记录表
 *
 * @TableName workflow_approval
 */
@TableName(value = "workflow_approval")
@Data
public class WorkflowApproval implements Serializable {
    /**
     * ID
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 工作流实例ID
     */
    private Long instanceId;

    /**
     * 步骤序号
     */
    private Integer step;

    /**
     * 步骤名称
     */
    private String stepName;

    /**
     * 审批人类型：system_admin / space_admin
     */
    private String approverType;

    /**
     * 审批人ID
     */
    private Long approverId;

    /**
     * approve / reject
     */
    private String action;

    /**
     * 审批意见
     */
    private String comment;

    /**
     * 创建时间
     */
    private Date createTime;

    private static final long serialVersionUID = 1L;
}