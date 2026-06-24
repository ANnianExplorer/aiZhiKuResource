package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import lombok.Data;

import java.io.Serializable;

/**
 * 热门资源查询请求（管理端，Top N 排行）
 *
 * @author yzh
 * @since 2026/6/24
 */
@Data
public class TopResourceRequest implements Serializable {
    /**
     * 资源类型筛选（可选）
     */
    private String targetType;

    /**
     * 时间范围：day/week/month，默认 week
     */
    private String period;

    /**
     * 返回数量，默认 10
     */
    private Integer limit;

    private static final long serialVersionUID = 1L;
}