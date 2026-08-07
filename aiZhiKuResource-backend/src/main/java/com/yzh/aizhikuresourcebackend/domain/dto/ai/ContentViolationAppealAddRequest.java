package com.yzh.aizhikuresourcebackend.domain.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 用户端提交违规复核申请请求
 * POST /contentViolation/appeal
 *
 * <p>用户对 IMS/AI 判定为误判的资源申请人工复核。userId 不信任前端，
 * 由 Controller 从 UserContext 强制覆盖（防替他人申请）。
 *
 * @author yzh
 * @since 2026/8/7
 */
@Data
public class ContentViolationAppealAddRequest implements Serializable {

    /**
     * 资源类型（picture / document / video，不能为空）
     */
    @NotBlank(message = "资源类型不能为空")
    private String targetType;

    /**
     * 资源 ID（不能为空）
     */
    @NotNull(message = "资源 ID 不能为空")
    private Long targetId;

    /**
     * 违规日志 ID（content_violation_log.id，不能为空）——申请精确关联到具体判定记录，
     * 管理端处理/查看详情均按此关联，避免同一资源多次违规时匹配错
     */
    @NotNull(message = "违规日志 ID 不能为空")
    private Long violationLogId;

    /**
     * 申请理由（必填，≤500）
     */
    @NotBlank(message = "申请理由不能为空")
    @Size(max = 500, message = "申请理由不能超过 500 字")
    private String reason;

    private static final long serialVersionUID = 1L;
}
