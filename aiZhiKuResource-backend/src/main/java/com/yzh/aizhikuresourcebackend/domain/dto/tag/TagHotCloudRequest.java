package com.yzh.aizhikuresourcebackend.domain.dto.tag;

import lombok.Data;

import java.io.Serializable;

/**
 * 查询 热门标签 和 标签云 请求 -- 管理员
 */
@Data
public class TagHotCloudRequest implements Serializable {

    /**
     * 目标类型（资源类型）
     */
    private String targetType;

    /**
     * 标签数量限制
     */
    private Integer limit;

    /**
     * 是否跳过缓存（强制刷新）
     */
    private Boolean noCache;

    private static final long serialVersionUID = 1L;
}