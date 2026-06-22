package com.yzh.aizhikuresourcebackend.domain.vo.category;

import com.yzh.aizhikuresourcebackend.domain.entity.Category;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 分类VO
 *
 * @author yzh
 * @since 2026/6/21
 */
@Data
public class CategoryVO implements Serializable {

    /**
     * 分类id
     */
    private Long id;

    /**
     * 分类名称
     */
    private String name;

    /**
     * 父级分类id
     */
    private Long parentId;

    /**
     * 分类层级
     */
    private Integer level;

    /**
     * 分类图标
     */
    private String icon;

    /**
     * 分类封面
     */
    private String coverImage;

    /**
     * 创建者ID（管理员）
     */
    private Long creatorId;

    /**
     * 分类创建者
     */
    private UserVO user;

    /**
     * 分类描述
     */
    private String description;

    /**
     * 排序序号
     */
    private Integer sortOrder;

    /**
     * 资源数量
     */
    private Integer resourceCount;

    /**
     * 状态：0-禁用; 1-正常
     */
    private Integer status;

    /**
     * 子分类列表（自引用，用 $ref 避免 OpenAPI 循环截断）
     */
    @ArraySchema(schema = @Schema(ref = "#/components/schemas/CategoryVO"))
    private List<CategoryVO> children;
    // children?: CategoryVO[]

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    private static final long serialVersionUID = 1L;

    /**
     * 对象转封装类
     */
    public static CategoryVO objToVo(Category category) {
        if (category == null) {
            return null;
        }
        CategoryVO categoryVO = new CategoryVO();
        BeanUtils.copyProperties(category, categoryVO);
        return categoryVO;
    }

    /**
     * 封装类转对象
     */
    public static Category voToObj(CategoryVO categoryVO) {
        if (categoryVO == null) {
            return null;
        }
        Category category = new Category();
        BeanUtils.copyProperties(categoryVO, category);
        return category;
    }
}