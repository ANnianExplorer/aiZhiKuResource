package com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 发表评论请求
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class CommentAddRequest implements Serializable {

    /**
     * 目标类型
     */
    @NotBlank(message = "资源类型不能为空")
    private String targetType;

    /**
     * 目标ID
     */
    @NotNull(message = "资源ID不能为空")
    private Long targetId;

    /**
     * 评论内容
     */
    @NotBlank(message = "评论内容不能为空")
    @Size(max = 2000, message = "评论内容不超过2000个字符")
    private String content;

    /**
     * 内容格式：text / markdown
     */
    private String contentFormat;

    /**
     * 评论附带图片URL列表（最多3张，单张≤2MB）
     */
    @Size(max = 3, message = "最多上传3张图片")
    private List<String> images;

    /**
     * 父评论ID（回复时传）
     */
    private Long parentId;

    /**
     * 回复目标用户ID
     */
    private Long replyToUserId;

    /**
     * 回复目标评论ID
     */
    private Long replyToCommentId;

    private static final long serialVersionUID = 1L;
}