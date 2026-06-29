package com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 评论 VO — 管理端
 * 对应接口：管理后台评论管理列表
 *
 * 管理端额外字段：
 *   - 审核状态、审核信息
 *   - 举报计数
 *   - 用户来源信息
 *   - 操作按钮依据
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class CommentAdminVO implements Serializable {

    /** ── 评论信息 ── */
    private Long id;
    private String targetType;
    private Long targetId;

    /** ── 评论者信息 ── */
    private Long userId;
    private String userName;
    private String userAvatar;

    /** ── 评论内容 ── */
    private String content;
    private String contentFormat;
    private List<String> images;

    /** ── 层级关系 ── */
    private Long parentId;
    private Long rootId;
    private Long replyToUserId;
    private String replyToUserName;
    private Integer depth;

    /** ── 互动计数 ── */
    private Integer likeCount;
    private Integer replyCount;

    /** ── 管理端专用：审核信息 ── */
    private Integer status;          // 0=待审核 1=已通过 2=已拒绝 3=已隐藏
    private String reviewMessage;
    private Long reviewerId;
    private String reviewerName;
    private Date reviewTime;

    /** ── 管理端专用：举报信息 ── */
    private Integer reportCount;

    /** ── 管理端专用：来源信息 ── */
    private String source;
    private String ip;

    /** ── 状态 ── */
    private Integer isTop;
    private Integer isFeatured;
    private Integer isEdited;
    private Integer editCount;

    /** ── 热度 ── */
    private Long hotScore;

    /** ── 资源上下文 ── */
    private String targetTitle;
    private String targetThumbnail;

    /** ── 时间 ── */
    private Date createTime;

    private static final long serialVersionUID = 1L;
}