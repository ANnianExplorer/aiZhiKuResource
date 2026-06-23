package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 互动状态查询请求
 */
@Data
public class InteractionStatusRequest implements Serializable {

    @NotBlank(message = "资源类型不能为空")
    private String targetType;

    @NotNull(message = "资源ID不能为空")
    private Long targetId;

    private static final long serialVersionUID = 1L;
}