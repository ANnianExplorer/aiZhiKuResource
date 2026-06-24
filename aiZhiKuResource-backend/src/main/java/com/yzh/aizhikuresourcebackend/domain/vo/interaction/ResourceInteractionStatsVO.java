package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;
/**
 * 资源互动统计 VO — 管理端
 * 用于：热门资源排行、资源详情页互动概览
 * 对应接口：GET /admin/resource/interaction/stats
 *
 * 管理端字段原则：
 *   - 提供完整计数 + 热度评分 + 趋势数据
 *   - 可按 targetType 筛选（图片/文档/视频）
 *   - 可按时间范围聚合
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class ResourceInteractionStatsVO implements Serializable {

    /**
     * 互动ID 包括 点赞、收藏
     */
    private Long id;

    /**
     * 互动类型
     */
    private String interactionType;

    /**
     * 资源类型
     */
    private String targetType;

    /**
     * 资源ID
     */
    private Long targetId;

    /**
     * 资源标题
     */
    private String targetTitle;

    /**
     * 资源缩略图
     */
    private String targetThumbnail;

    /**
     * 来源：web/ios/android/api
     */
    private String source;

    /**
     * 操作IP地址
     */
    private String ip;

    /**
     * 操作用户ID
     */
    private Long userId;

    /**
     * 资源作者
     */
    private String authorName;

    /** ── 互动计数 ── */
    private Integer likeCount;
    private Integer favoriteCount;
    private Integer commentCount;

    /** ── 综合热度分（自定义公式，可配置权重）── */
    private Long hotScore;

    /** ── 趋势指标（最近7天） ── */

    /** 最近7天新增点赞 */
    private Integer recentLikeCount;
    /** 最近7天新增收藏 */
    private Integer recentFavoriteCount;
    /** 最近7天新增评论 */
    private Integer recentCommentCount;

    /** ── 资源元信息 ── */
    private Date createTime;
    private Date updateTime;

    private static final long serialVersionUID = 1L;
}