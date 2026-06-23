package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 收藏/取消收藏请求
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class InteractionFavoriteRequest implements Serializable {
    @NotBlank(message = "资源类型不能为空")
    private String targetType;

    @NotNull(message = "资源ID不能为空")
    private Long targetId;

    /**
     * 收藏夹ID（不传则放入默认收藏夹）
     */
    private Long folderId;

    private static final long serialVersionUID = 1L;
}