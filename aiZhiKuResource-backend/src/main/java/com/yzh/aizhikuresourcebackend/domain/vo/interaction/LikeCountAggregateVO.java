package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.Data;

/**
 * 关系表按资源聚合的点赞数投影。
 *
 * <p>对账以 {@code resource_interaction} 为事实源，本投影只承载
 * {@code targetType + targetId + COUNT(*)} 三列，不对外暴露。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Data
public class LikeCountAggregateVO {

    /** 资源类型 */
    private String targetType;

    /** 资源 ID */
    private Long targetId;

    /** 点赞关系数 */
    private Long total;
}
