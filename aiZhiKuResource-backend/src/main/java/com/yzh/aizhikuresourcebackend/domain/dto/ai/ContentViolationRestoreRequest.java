package com.yzh.aizhikuresourcebackend.domain.dto.ai;

import lombok.Data;

import jakarta.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 管理端违规资源恢复请求
 * POST /admin/contentViolation/restore
 *
 * <p>恢复语义：将 Layer 0 误判软删（handledAction=soft_delete）的资源 isDelete 1→0，
 * 并回填日志 restoredBy / restoredAt。仅未恢复过的记录允许恢复。
 *
 * @author yzh
 * @since 2026/8/7
 */
@Data
public class ContentViolationRestoreRequest implements Serializable {

    /**
     * 违规日志主键（不能为空）
     */
    @NotNull(message = "logId 不能为空")
    private Long logId;

    private static final long serialVersionUID = 1L;
}
