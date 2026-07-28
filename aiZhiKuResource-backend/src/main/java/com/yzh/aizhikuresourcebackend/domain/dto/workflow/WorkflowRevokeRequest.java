package com.yzh.aizhikuresourcebackend.domain.dto.workflow;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 用户撤回审核申请请求
 * POST /workflow/revoke
 *
 * @author yzh
 * @since 2026/7/28
 */
@Data
public class WorkflowRevokeRequest implements Serializable {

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


    private static final long serialVersionUID = 1L;
}
