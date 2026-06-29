package com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 评论 VO — 用户端 - 我的评论列表
 *
 * @author yzh
 * @since 2026/6/29
 */
@Data
public class MyCommentVO implements Serializable {

    /**
     * ── 评论信息 ──
     */
    private Long id;
    private String targetType;
    private Long targetId;

    /**
     * ── 评论者信息 ──
     */
    private Long userId;

    /**
     * ── 评论内容 ──
     */
    private String content;
    private String contentFormat;
    private List<String> images;

    /**
     * ── 层级关系 ──
     */
    private Long parentId;
    private Long rootId;
    private Long replyToUserId;
    private String replyToUserName;
    private Long replyToCommentId;
    private Integer depth;

    /**
     * ── 互动计数 ──
     */
    private Integer likeCount;
    private Integer replyCount;

    /**
     * ── 状态（用户可见的） ──
     */
    private Integer isTop;
    private Integer isFeatured;
    private Boolean liked;          // 当前用户是否已点赞该评论
    private Integer status;         // 审核状态：0=待审核, 1=已通过, 2=已拒绝, 3=已隐藏
    private String reviewMessage;   // 审核备注（仅拒绝时展示给用户）

    /**
     * ── 时间 ──
     */
    private Date createTime;

    private static final long serialVersionUID = 1L;
}
