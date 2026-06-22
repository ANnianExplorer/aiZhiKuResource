package com.yzh.aizhikuresourcebackend.domain.dto.category;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 分类查询请求参数
 *
 * @author yzh
 * @since 2026/6/21
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class CategoryQueryRequest extends PageRequest implements Serializable {

    /**
     * 分类id
     */
    private Long id;

    /**
     * 分类名称
     */
    private String name;

    /**
     * 搜索关键词
     */
    private String searchText;

    /**
     * 父级分类id
     */
    private Long parentId;

    /**
     * 创建者 id
     */
    private Long creatorId;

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
     * 分类描述
     */
    private String description;

//    /**
//     * 排序序号
//     */
//    private Integer sortOrder; 用于权重排序，管理员根据传入的值来设置相关分类在某个树路径上的排序序号

    /**
     * 资源数量
     */
    private Integer resourceCount;

    /**
     * 状态：0-禁用; 1-正常
     */
    private Integer status;

    /**
     * 开始编辑时间
     */
    private Date startEditTime;

    /**
     * 结束编辑时间
     */
    private Date endEditTime;

    private static final long serialVersionUID = 1L;
}