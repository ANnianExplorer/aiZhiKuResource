package com.yzh.aizhikuresourcebackend.domain.dto.tag;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 新增标签请求（管理员）
 *
 * @author yzh
 * @since 2026-06-30
 */
@Data
public class TagAddRequest implements Serializable {
    /**
     * 标签名称
     */
    @NotBlank(message = "标签名称不能为空")
    @Size(max = 16, message = "标签名称不超过16个字符")
    @Pattern(regexp = "^[\\w\\u4e00-\\u9fa5 .-]{1,64}$")
    private String name;

    /**
     * 标签图标URL
     */
    @Size(max = 256)
    @Pattern(regexp = "^https?://[\\w\\d./-]+\\.(png|jpg|jpeg|gif)$")
    private String icon;

    /**
     * 标签颜色（HEX）
     */
    @Size(max = 20)
    private String color;

    /**
     * 标签描述
     */
    @Size(max = 256)
    private String description;

    /**
     * 来源：system / user
     */
    private String source;

    /**
     * 是否官方标签
     */
    private Integer isOfficial;

    private static final long serialVersionUID = 1L;
}