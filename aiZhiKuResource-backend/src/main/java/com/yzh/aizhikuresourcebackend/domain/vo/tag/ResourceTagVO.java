package com.yzh.aizhikuresourcebackend.domain.vo.tag;

import lombok.Data;

import java.io.Serializable;

/**
 * 关联VO
 *
 * @author yzh
 * @since 2026/6/30
 **/
@Data
public class ResourceTagVO implements Serializable {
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

    private static final long serialVersionUID = 1L;
}
