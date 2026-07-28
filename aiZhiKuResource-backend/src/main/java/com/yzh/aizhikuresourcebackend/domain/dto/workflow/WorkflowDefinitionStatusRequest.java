package com.yzh.aizhikuresourcebackend.domain.dto.workflow;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 更新工作流定义状态请求
 *
 * @author yzh
 * @since 2026/7/28
 */
@Data
public class WorkflowDefinitionStatusRequest implements Serializable {

    /**
     * 工作流定义 ID
     */
    @NotNull(message = "工作流定义 ID 不能为空")
    private Long id;

    /**
     * 状态：enable / disable
     */
    @NotNull(message = "状态不能为空")
    private Integer status;

    private static final long serialVersionUID = 1L;
}
