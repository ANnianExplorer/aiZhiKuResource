package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.service.review.AuditableResource;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 图片
 * @TableName picture
 */
@TableName(value ="picture")
@Data
public class Picture implements Serializable, AuditableResource {
    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 图片 url
     */
    private String url;

    /**
     * 图片名称
     */
    private String name;

    /**
     * 简介
     */
    private String introduction;

    /**
     * 分类
     */
    private String category;

    /**
     * 分类id
     */
    private Long categoryId;

    /**
     * 标签（JSON 数组）
     */
    private String tags;

    /**
     * 图片体积
     */
    private Long picSize;

    /**
     * 图片宽度
     */
    private Integer picWidth;

    /**
     * 图片高度
     */
    private Integer picHeight;

    /**
     * 图片宽高比例
     */
    private Double picScale;

    /**
     * 图片格式
     */
    private String picFormat;

    /**
     * 创建用户 id
     */
    private Long userId;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 编辑时间
     */
    private Date editTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 是否删除
     */
    @TableLogic
    private Integer isDelete;

    /**
     * 状态：0-待审核; 1-通过; 2-拒绝
     */
    private Integer reviewStatus;

    /**
     * 审核信息
     */
    private String reviewMessage;

    /**
     * 审核人 id
     */
    private Long reviewerId;

    /**
     * 审核人名称
     */
    private String reviewerName;

    /**
     * 审核时间
     */
    private Date reviewTime;

    /**
     * 缩略图
     */
    private String thumbnailUrl;

    /**
     * 空间id
     */
    private Long spaceId;

    /**
     * 主色调
     */
    private String picColor;

    /**
     * 访问权限
     */
    private String visibility;    // SHARED / TEAM / PRIVATE

    /**
     * 发布时间
     */
    private Date publishTime;     // 审核通过后的公开时间


    @TableField(exist = false)
    private static final long serialVersionUID = 1L;


    // ═══════════════════ AuditableResource 接口实现 ═══════════════════
    @Override
    public ResourceTypeEnum getTargetType() {
        return ResourceTypeEnum.PICTURE;
    }

    @Override
    public Long getTargetId() {
        return this.getId();
    }

    @Override
    public String getTitle() {
        return this.getName();  // ← Picture 字段叫 name
    }
}