package com.yzh.aizhikuresourcebackend.domain.entity;

import lombok.Data;

/**
 * 定义工作流步骤
 *
 * @author yzh
 * @since 2026/7/27
 **/
@Data
public class WorkflowStep {

    /**
     * 步骤序号，从 1 开始
     */
    private Integer step;

    /**
     * 步骤名称，如"团队管理员审核"
     */
    private String name;

    /**
     * 审批人类型，决定由谁来审批：
     * system_admin — 系统管理员（user 表 userRole = 'admin'）
     * space_admin  — 空间管理员（space_user 表 spaceRole = 'admin'），系统管理员可代为审批
     */
    private String approverType;

    /**
     * 是否必审。
     * true（当前所有步骤）= 必须人工审批，不可跳过。
     * false = 步骤存在但可被忽略（预留，当前未使用）。
     */
    private boolean required;
}
