package com.yzh.aizhikuresourcebackend.domain.entity;

import lombok.Data;

import java.io.Serializable;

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
     * 新增：权限判断必需
     */
    private Long spaceId;

    private static final long serialVersionUID = 1L;
}