package com.yzh.aizhikuresourcebackend.domain.entity;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 资源基本信息（跨资源类型的统一结构）
 */
@Data
public class ResourceInfo implements Serializable {

    /**
     * 资源ID
     */
    private Long id;

    /**
     * 资源标题（图片名/文档名/视频名）
     */
    private String title;

    /**
     * 描述
     */
    private String description;

    /**
     * 缩略图 URL
     */
    private String thumbnail;

    /**
     * 作者ID
     */
    private Long authorId;

    /**
     * 空间 ID（权限判断）
     */
    private Long spaceId;

    /**
     * 资源格式（文档 fileFormat / 图片 picFormat 等，按资源类型语义使用）
     */
    private String fileFormat;

    /**
     * 分类名称
     */
    private String CategoryName;

    /**
     * 标签
     */
    private List<String> tags;

    private static final long serialVersionUID = 1L;
}