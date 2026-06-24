package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 互动趋势查询请求（管理端，Dashboard 图表）
 *
 * @author yzh
 * @since 2026/6/24
 */
@Data
public class InteractionTrendRequest implements Serializable {
    /**
     * 资源类型筛选（可选，不传则汇总所有）
     */
    private String targetType;

    /**
     * 开始日期
     */
    @NotNull(message = "开始日期不能为空")
    private Date startDate;

    /**
     * 结束日期
     */
    @NotNull(message = "结束日期不能为空")
    private Date endDate;

    private static final long serialVersionUID = 1L;
}