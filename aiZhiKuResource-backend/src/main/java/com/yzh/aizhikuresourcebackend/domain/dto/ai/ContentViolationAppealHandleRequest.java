package com.yzh.aizhikuresourcebackend.domain.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 管理端处理违规复核申请请求
 * POST /admin/contentViolation/appealHandle
 *
 * <p>action 值域：approve（同意恢复——事务内复用违规日志恢复链路）/ reject（驳回——维持违规判定，remark 回显用户端）。
 *
 * @author yzh
 * @since 2026/8/7
 */
@Data
public class ContentViolationAppealHandleRequest implements Serializable {

    /**
     * 复核申请主键（不能为空）
     */
    @NotNull(message = "申请 ID 不能为空")
    private Long appealId;

    /**
     * 处理动作（不能为空）：approve / reject
     */
    @NotBlank(message = "处理动作不能为空")
    private String action;

    /**
     * 处理备注（驳回时建议填写原因，≤500；回显给用户）
     */
    @Size(max = 500, message = "处理备注不能超过 500 字")
    private String remark;

    private static final long serialVersionUID = 1L;
}
