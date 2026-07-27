package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.service.review.AuditableResource;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 文档资源表
 * @TableName document
 */
@TableName(value ="document")
@Data
public class Document implements Serializable, AuditableResource {
    /**
     * id
     *
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 上传者ID
     */
    private Long userId;

    /**
     * 所属空间ID
     */
    private Long spaceId;

    /**
     * 分类ID
     */
    private Long categoryId;

    /**
     * 文档标题
     */
    private String title;

    /**
     * 文档描述
     */
    private String description;

    /**
     * 文档存储URL
     */
    private String url;

    /**
     * 缩略图URL（首页截图）
     */
    private String thumbnailUrl;

    /**
     * 文件大小(字节)
     */
    private Long fileSize;

    /**
     * 文件格式：pdf/docx/xlsx/pptx/txt/md
     */
    private String fileFormat;

    /**
     * SHA-256 是 256 位长度的哈希值，用于对文件进行唯一标识。
     */
    private String sha256;

    /**
     * 页数（PDF/文档）
     */
    private Integer pageCount;

    /**
     * 字数（文本类文档）
     */
    private Integer wordCount;

    /**
     * 标签数组
     */
    private Object tags;

    /**
     * 主色调（封面提取）
     */
    private String color;

    /**
     * 扩展元数据（作者、版本等）
     */
    private Object metadata;

    /**
     * 可见性：private/team/shared
     */
    private String visibility;

    /**
     * 审核状态：0=待审核 1=通过 2=拒绝
     */
    private Integer reviewStatus;

    /**
     * 审核备注
     */
    private String reviewMessage;

    /**
     * 审核人ID
     */
    private Long reviewerId;

    /**
     * 审核时间
     */
    private Date reviewTime;

    /**
     * 发布时间
     */
    private Date publishTime;

    /**
     * 浏览量
     */
    private Integer viewCount;

    /**
     * 下载量
     */
    private Integer downloadCount;

    /**
     * 是否置顶
     */
    private Integer isTop;

    /**
     * 是否精选
     */
    private Integer isFeatured;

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
     * 是否删除
     */
    @TableLogic
    private Integer isDelete;

    private static final long serialVersionUID = 1L;

    //  ------------------------- AuditableResource 接口实现 -------------------------
    @Override public ResourceTypeEnum getTargetType() {
        return ResourceTypeEnum.DOCUMENT;
    }
    @Override public Long getTargetId() {
        return this.getId();
    }
}