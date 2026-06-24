package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 收藏夹表
 * @TableName favorite_folder
 */
@TableName(value ="favorite_folder")
@Data
public class FavoriteFolder implements Serializable {
    /**
     * ID
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 所属用户ID
     */
    private Long userId;

    /**
     * 收藏夹名称
     */
    private String name;

    /**
     * 收藏夹描述
     */
    private String description;

    /**
     * 封面图URL
     */
    private String coverImage;

    /**
     * 是否默认收藏夹：0=否 1=是
     */
    private Integer isDefault;

    /**
     * 收藏资源数（冗余计数，定时校准）
     */
    private Integer resourceCount;

    /**
     * 排序权重
     */
    private Integer sortOrder;

    /**
     * 是否私有：0=公开 1=私有
     */
    private Integer isPrivate;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

//    /**
//     * 是否删除：0=否 1=是
//     */
//    @TableLogic
//    private Integer isDelete;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}