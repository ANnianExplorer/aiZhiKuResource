package com.yzh.aizhikuresourcebackend.domain.dto.tag;

import lombok.Data;

import java.io.Serializable;

/**
 * 资源标签列表
 *
 * @author yzh
 * @since 2026/6/30
 **/
@Data
public class ResourceTagsQueryRequest implements Serializable {

    /**
     * 资源类型
     */
    private String targetType;

    /**
     * 资源id
     */
    private Long targetId;

    private static final long serialVersionUID = 1L;

}
