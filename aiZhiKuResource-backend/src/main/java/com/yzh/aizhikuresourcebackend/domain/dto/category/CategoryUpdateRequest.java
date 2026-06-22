package com.yzh.aizhikuresourcebackend.domain.dto.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 编辑分类请求
 *
 * @author yzh
 * @since 2026/6/21
 */
@Data
public class CategoryUpdateRequest implements Serializable {
    /**
     * id
     */
    private Long id;

    /**
     * 分类名称
     */
    @NotBlank(message = "分类名称不能为空")
    @Size(max = 64)
    private String name;

    /**
     * 分类图标
     */
    @Size(max = 256)
    private String icon;

    /**
     * 分类封面
     */
    @Size(max = 512)
    private String coverImage;

    /**
     * 分类描述
     */
    @Size(max = 256)
    private String description;

    /**
     * 排序序号
     */
    private Integer sortOrder;

    private static final long serialVersionUID = 1L;
}