package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 工作流定义表
 *
 * @TableName workflow_definition
 */
@TableName(value = "workflow_definition")
@Data
public class WorkflowDefinition implements Serializable {
    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 工作流名称
     */
    private String name;

    /**
     * 类型: direct_admin_review / team_shared_review
     */
    private String type;

    /**
     *
     */
    private String description;

    /**
     * 工作流步骤配置
     */
    private Object config;

    /**
     * 状态：0=禁用 1=启用
     */
    private Integer status;

    /**
     *
     */
    private Date createTime;

    /**
     *
     */
    private Date updateTime;

    /**
     * 是否删除
     */
    @TableLogic
    private Integer isDelete;

    private static final long serialVersionUID = 1L;
}