package com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 评论 VO — 用户端
 * 对应接口：GET /comment/list, GET /comment/{id}/replies, GET /comment/mine
 *
 * 用户端字段原则：
 *   - 不暴露 ip、userAgent、source、reviewMessage、reviewerId 等内部字段
 *   - 不暴露 reportCount（用户不需要看到举报计数）
 *   - liked 只在当前用户已登录时填充
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class CommentVO implements Serializable {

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
    private Long replyToCommentId;
    private Integer depth;

    /** ── 互动计数 ── */
    private Integer likeCount;
    private Integer replyCount;

    /** ── 状态（用户可见的） ── */
    private Integer isTop;
    private Integer isFeatured;
    private Boolean liked;          // 当前用户是否已点赞该评论

    /** ── 编辑信息 ── */
    private Integer isEdited;
    private Integer editCount;
    private Date editTime;

    /** ── 资源上下文（"我的评论"列表需要） ── */
    private String targetTitle;
    private String targetThumbnail;

    /** ── 时间 ── */
    private Date createTime;

    /** ── 子回复（顶级评论附带前 N 条） ── */
    @ArraySchema(schema = @Schema(ref = "#/components/schemas/CommentVO"))
    private List<CommentVO> replies;

    private static final long serialVersionUID = 1L;
}
