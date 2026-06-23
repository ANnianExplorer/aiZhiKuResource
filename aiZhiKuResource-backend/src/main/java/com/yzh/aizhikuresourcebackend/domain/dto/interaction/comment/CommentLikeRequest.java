package com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 评论点赞/取消请求
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class CommentLikeRequest implements Serializable {
    @NotNull(message = "评论ID不能为空")
    private Long commentId;

    private static final long serialVersionUID = 1L;
}
