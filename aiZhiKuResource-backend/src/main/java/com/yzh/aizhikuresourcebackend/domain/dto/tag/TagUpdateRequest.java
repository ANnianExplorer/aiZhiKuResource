package com.yzh.aizhikuresourcebackend.domain.dto.tag;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 编辑标签请求（管理员）
 *
 * @author yzh
 * @since 2026-06-30
 */
@Data
public class TagUpdateRequest implements Serializable {

    /**
     * 标签ID
     */
    @NotNull(message = "标签ID不能为空")
    private Long id;

    @Size(max = 64)
    private String name;

    @Size(max = 256)
    private String icon;

    @Size(max = 20)
    private String color;

    @Size(max = 256)
    private String description;

    /**
     * 是否官方标签：0=否 1=是
     */
    private Integer isOfficial;

    /**
     * 来源：system / user
     */
    @Pattern(regexp = "^(system|user)$", message = "来源只能是 system 或 user")
    private String source;

    private static final long serialVersionUID = 1L;
}