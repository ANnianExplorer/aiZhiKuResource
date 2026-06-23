package com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin;

import lombok.Data;

import java.io.Serializable;
/**
 * 互动趋势 VO — 管理端
 * 用于：管理后台 Dashboard 图表（按天聚合的互动趋势）
 * 对应接口：GET /admin/resource/interaction/trend
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class InteractionTrendVO implements Serializable {
    /**
     * 日期（yyyy-MM-dd）
     */
    private String date;

    /** 资源类型（可选，不传则汇总所有类型） */
    private String targetType;

    /** ── 当日新增计数 ── */
    /**
     * 点赞计数
     */
    private Integer likeCount;
    /**
     * 收藏计数
     */
    private Integer favoriteCount;
    /**
     * 评论计数
     */
    private Integer commentCount;

    /** ── 累计计数 ── */
    /**
     * 累计点赞计数
     */
    private Integer totalLikeCount;
    /**
     * 累计收藏计数
     */
    private Integer totalFavoriteCount;
    /**
     * 累计评论计数
     */
    private Integer totalCommentCount;

    private static final long serialVersionUID = 1L;
}