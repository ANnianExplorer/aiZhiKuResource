package com.yzh.aizhikuresourcebackend.domain.dto.workflow;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 审批操作请求（通过 / 拒绝）
 * POST /admin/workflow/approve
 *
 * @author yzh
 * @since 2026/7/27
 */
@Data
public class WorkflowApproveRequest implements Serializable {

    /**
     * 工作流实例 ID
     */
    @NotNull(message = "工作流实例ID不能为空")
    private Long instanceId;

    /**
     * true = 通过，false = 拒绝
     */
    private boolean approved;

    /**
     * 审批意见（可选；拒绝时强烈建议填写，申请人通知中会展示）
     */
    @Size(max = 500, message = "审批意见不超过 500 字")
    private String comment;

    private static final long serialVersionUID = 1L;
}