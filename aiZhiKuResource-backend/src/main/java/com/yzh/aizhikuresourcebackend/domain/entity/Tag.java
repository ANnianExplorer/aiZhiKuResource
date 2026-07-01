package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 标签表
 *
 * @TableName tag
 */
@TableName(value = "tag")
@Data
public class Tag implements Serializable {
    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 标签名称
     */
    private String name;

    /**
     * 标签图标URL
     */
    private String icon;

    /**
     * 标签颜色（HEX）
     */
    private String color;

    /**
     * 标签描述
     */
    private String description;

    /**
     * 关联资源数（冗余计数）
     */
    private Integer resourceCount;

    /**
     * 来源：system=系统预设 user=用户创建
     */
    private String source;

    /**
     * 创建者ID（用户创建时）
     */
    private Long creatorId;

    /**
     * 状态：0=禁用 1=启用
     */
    private Integer status;

    /**
     * 是否官方标签：0=否 1=是（官方标签优先展示）
     */
    private Integer isOfficial;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 修改时间
     */
    private Date editTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 是否删除：0=未删除 1=已删除
     */
    @TableLogic
    private Integer isDelete;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}