package com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment;

import lombok.Data;

import java.io.Serializable;

/**
 * 删除评论请求
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class CommentDeleteRequest implements Serializable {

    /**
     * 评论id
     */
    private Long id;


    private static final long serialVersionUID = 1L;
}