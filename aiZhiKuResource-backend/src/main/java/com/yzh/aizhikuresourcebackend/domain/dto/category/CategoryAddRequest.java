package com.yzh.aizhikuresourcebackend.domain.dto.category;

import com.baomidou.mybatisplus.annotation.TableField;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 分类VO
 *
 * @author yzh
 * @since 2026/6/21
 */
@Data
public class CategoryAddRequest implements Serializable {
    /**
     * 分类名称
     */
    @NotBlank(message = "分类名称不能为空")
    @Size(max = 64, message = "分类名称不超过64个字符")
    private String name;

    /**
     * 父分类ID（0 或 null = 顶级分类）
     */
    private Long parentId;

    /**
     * 分类图标 URL
     */
    @Size(max = 256, message = "图标URL不超过256个字符")
    private String icon;

    /**
     * 分类封面图URL
     */
    @Size(max = 512, message = "封面图URL不超过512个字符")
    private String coverImage;

    /**
     * 分类描述
     */
    @Size(max = 256, message = "描述不超过256个字符")
    private String description;

    /**
     * 排序权重（越大越前）
     */
    private Integer sortOrder;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}