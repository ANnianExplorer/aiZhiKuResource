package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 资源-标签关联表
 *
 * @TableName resource_tag
 */
@TableName(value = "resource_tag")
@Data
public class ResourceTag implements Serializable {
    /**
     * 主键
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 资源类型：picture/document/video
     */
    private String targetType;

    /**
     * 资源ID
     */
    private Long targetId;

    /**
     * 标签ID
     */
    private Long tagId;

    /**
     * 打标签的用户ID
     */
    private Long userId;

    /**
     * 打标签时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}