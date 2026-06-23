package com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 热门资源排行 VO — 管理端
 * 用于：热门资源 Top N 排行榜
 * 对应接口：GET /admin/resource/interaction/top
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class TopResourceVO implements Serializable {
    /**
     * 排名
     */
    private Integer rank;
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
     * 资源作者
     */
    private String authorName;

    /** ── 互动指标 ── */
    private Integer likeCount;
    private Integer favoriteCount;
    private Integer commentCount;
    private Long hotScore;

    /** ── 时间范围内的增量 ── */
    private Integer periodLikeDelta;
    private Integer periodFavoriteDelta;
    private Integer periodCommentDelta;

    private Date createTime;

    private static final long serialVersionUID = 1L;
}