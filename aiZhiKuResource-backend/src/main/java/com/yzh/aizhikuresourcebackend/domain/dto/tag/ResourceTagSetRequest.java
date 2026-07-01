package com.yzh.aizhikuresourcebackend.domain.dto.tag;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 设置资源标签请求
 */
@Data
public class ResourceTagSetRequest implements Serializable {
    /**
     * 资源类型
     */
    @NotBlank(message = "资源类型不能为空")
    private String targetType;

    /**
     * 资源ID
     */
    @NotNull(message = "资源ID不能为空")
    private Long targetId;

    /**
     * 标签名称列表（全量替换）
     * 后端额外校验：最多 10 个，名称 trim + 去重
     */
    @NotEmpty(message = "标签列表不能为空")
    @Size(max = 10, message = "每个资源最多 10 个标签")
    private List<String> tags;

    private static final long serialVersionUID = 1L;
}