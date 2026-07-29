package com.yzh.aizhikuresourcebackend.domain.dto.workflow;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 跨空间共享请求
 * POST /admin/workflow/crossSpaceShare
 *
 * @author yzh
 * @since 2026/7/29
 */
@Data
public class CrossSpaceShareRequest implements Serializable {

    /**
     * 源资源类型（picture / document / video）
     */
    @NotNull(message = "源资源类型不能为空")
    private String sourceBizType;

    /**
     * 源资源 ID
     */
    @NotNull(message = "源资源ID不能为空")
    private Long sourceBizId;

    /**
     * 资源所属空间 ID
     */
    @NotNull(message = "源空间ID不能为空")
    private Long sourceSpaceId;

    /**
     * 目标团队空间 ID
     */
    @NotNull(message = "目标空间ID不能为空")
    private Long targetSpaceId;

    private static final long serialVersionUID = 1L;
}
