package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 资源分类表
 *
 * @TableName category
 */
@TableName(value = "category")
@Data
public class Category implements Serializable {
    /**
     * 分类ID
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 分类名称
     */
    private String name;

    /**
     * 父分类ID（NULL=顶级分类）
     */
    private Long parentId;

    /**
     * 层级：1=一级 2=二级 3=三级
     */
    private Integer level;

    /**
     * 层级路径，如 /1/5/12/（便于树形查询）
     */
    private String path;

    /**
     * 分类图标URL
     */
    private String icon;

    /**
     * 分类封面图URL
     */
    private String coverImage;

    /**
     * 分类描述
     */
    private String description;

    /**
     * 排序权重（越大越前）
     */
    private Integer sortOrder;

    /**
     * 该分类下的资源数量（冗余计数）
     */
    private Integer resourceCount;

    /**
     * 状态：0=禁用 1=启用
     */
    private Integer status;

    /**
     * 创建者ID（管理员）
     */
    private Long creatorId;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 是否删除：0=否 1=是（逻辑删除）
     */
    @TableLogic
    private Integer isDelete;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}