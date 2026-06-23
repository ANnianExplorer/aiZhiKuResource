package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 点赞/取消点赞请求
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class InteractionLikeRequest implements Serializable {

    @NotBlank(message = "资源类型不能为空")
    private String targetType;

    @NotNull(message = "资源ID不能为空")
    private Long targetId;

    private static final long serialVersionUID = 1L;
}