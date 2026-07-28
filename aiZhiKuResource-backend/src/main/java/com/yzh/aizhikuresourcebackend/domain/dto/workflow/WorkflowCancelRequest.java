package com.yzh.aizhikuresourcebackend.domain.dto.workflow;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 管理员取消审核申请请求
 * POST /admin/workflow/cancel
 *
 * @author yzh
 * @since 2026/7/27
 */
@Data
public class WorkflowCancelRequest implements Serializable {

    /**
     * 资源类型：picture / document / video
     * 与 WorkflowInstance.bizType 对应
     */
    @NotBlank(message = "资源类型不能为空")
    private String bizType;

    /**
     * 资源 ID（与 WorkflowInstance.bizId 对应）
     */
    @NotNull(message = "资源ID不能为空")
    private Long bizId;

    /**
     * 撤销原因
     */
    @NotBlank(message = "撤销原因不能为空")
    private String reason;

    private static final long serialVersionUID = 1L;
}
