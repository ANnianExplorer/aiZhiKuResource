package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 资源互动统计查询请求（管理端，热门资源排行）
 * @author yzh
 * @since 2026/6/24
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class InteractionStatsQueryRequest extends PageRequest implements Serializable {
    /**
     * 资源类型筛选
     */
    private String targetType;

    /**
     * 时间范围：最近N天
     */
    private Integer recentDays;

    private static final long serialVersionUID = 1L;
}