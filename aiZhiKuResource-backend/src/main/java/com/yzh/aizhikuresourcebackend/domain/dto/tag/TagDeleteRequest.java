package com.yzh.aizhikuresourcebackend.domain.dto.tag;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 删除标签请求（管理员）
 *
 * @author yzh
 * @since 2026-06-30
 */
@Data
public class TagDeleteRequest implements Serializable {

    /**
     * 标签ID
     */
    @NotNull(message = "标签ID不能为空")
    private Long id;

    private static final long serialVersionUID = 1L;
}