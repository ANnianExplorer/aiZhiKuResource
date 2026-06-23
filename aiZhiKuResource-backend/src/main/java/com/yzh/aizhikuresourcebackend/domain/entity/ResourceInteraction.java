package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 资源互动表（点赞+收藏，物理删除）
 * @TableName resource_interaction
 */
@TableName(value ="resource_interaction")
@Data
public class ResourceInteraction implements Serializable {
    /**
     * 主键ID
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 资源类型：picture/document/video
     */
    private String targetType;

    /**
     * 资源ID（指向对应资源表主键）
     */
    private Long targetId;

    /**
     * 互动类型：like/favorite
     */
    private String interactionType;

    /**
     * 操作用户ID
     */
    private Long userId;

    /**
     * 收藏夹ID（仅收藏类型）
     */
    private Long folderId;

    /**
     * 扩展数据（预留）
     */
    private Object extraData;

    /**
     * 来源：web/ios/android/api
     */
    private String source;

    /**
     * 操作IP地址
     */
    private String ip;

    /**
     * 浏览器UA
     */
    private String userAgent;

    /**
     * 互动时间
     */
    private Date createTime;

    /**
     * 更新操作时间
     */
    private Date updateTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}