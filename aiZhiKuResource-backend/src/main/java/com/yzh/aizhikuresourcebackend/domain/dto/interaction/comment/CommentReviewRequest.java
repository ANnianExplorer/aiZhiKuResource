package com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment;

import lombok.Data;

import java.io.Serializable;

/**
 * 评论审核
 *
 * @author yzh
 * @since 2026/6/29
 **/
@Data
public class CommentReviewRequest implements Serializable {

    /**
     * 评论id
     */
    private Long commentId;

    /**
     * 审核状态
     */
    private Integer status;

    /**
     * 审核信息
     */
    private String reviewMessage;


    private static final long serialVersionUID = 1L;
}
