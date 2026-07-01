package com.yzh.aizhikuresourcebackend.domain.dto.tag;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 标签搜索资源请求
 *
 * @author yzh
 * @since 2026/7/1
 **/
@Data
public class ResourceSearchByTagsRequest implements Serializable {

    /**
     * 目标类型
     */
    private String targetType;

    /**
     * 标签id列表
     */
    private List<Long> tagIds;

    /**
     * 数量限制
     */
    private int limit;

    private static final long serialVersionUID = 1L;
}
