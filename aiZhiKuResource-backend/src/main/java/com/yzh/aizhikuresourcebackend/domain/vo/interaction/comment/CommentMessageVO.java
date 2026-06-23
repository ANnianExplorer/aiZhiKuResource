package com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 评论通知 VO — 用户端
 * 对应接口：GET /comment/message/list
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class CommentMessageVO implements Serializable {
    private Long id;

    /** 消息类型：reply=被回复 like=评论被点赞 */
    private String messageType;

    /** ── 触发通知的用户 ── */
    private Long fromUserId;
    private String fromUserName;
    private String fromUserAvatar;

    /** ── 关联评论 ── */
    private Long commentId;
    /** 评论内容截断（前 50 字符） */
    private String commentContentBrief;

    /** ── 关联资源 ── */
    private String targetType;
    private Long targetId;
    private String targetTitle;

    /** 是否已读 */
    private Integer isRead;

    /** 通知时间 */
    private Date createTime;

    private static final long serialVersionUID = 1L;
}