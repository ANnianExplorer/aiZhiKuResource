package com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 编辑评论请求
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class CommentUpdateRequest implements Serializable {

    /**
     * 评论id
     */
    private Long id;

    /**
     * 评论内容
     */
    @NotBlank(message = "评论内容不能为空")
    @Size(max = 2000)
    private String content;

    private static final long serialVersionUID = 1L;
}