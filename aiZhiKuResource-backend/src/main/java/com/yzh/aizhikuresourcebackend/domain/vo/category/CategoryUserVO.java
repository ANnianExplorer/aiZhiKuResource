package com.yzh.aizhikuresourcebackend.domain.vo.category;

import com.yzh.aizhikuresourcebackend.domain.entity.Category;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.util.List;

@Data
public class CategoryUserVO implements Serializable {

    /**
     * 分类id
     */
    private Long id;
    /**
     * 分类名称
     */
    private String name;
    /**
     * 分类图标
     */
    private String icon;
    /**
     * 分类描述
     */
    private String description;
    /**
     * 资源数量
     */
    private Integer resourceCount;
    /**
     * 子分类列表（自引用，用 $ref 避免 OpenAPI 循环截断）
     */
    @ArraySchema(schema = @Schema(ref = "#/components/schemas/CategoryUserVO"))
    private List<CategoryUserVO> children;
    // children?: CategoryUserVO[]

    private static final long serialVersionUID = 1L;

    public static CategoryUserVO objToVo(Category category) {
        if (category == null) {
            return null;
        }
        CategoryUserVO categoryUserVO = new CategoryUserVO();
        BeanUtils.copyProperties(category, categoryUserVO);
        return categoryUserVO;
    }

    public static Category voToObj(CategoryUserVO categoryUserVO) {
        if (categoryUserVO == null) {
            return null;
        }
        Category category = new Category();
        BeanUtils.copyProperties(categoryUserVO, category);
        return category;
    }
}
