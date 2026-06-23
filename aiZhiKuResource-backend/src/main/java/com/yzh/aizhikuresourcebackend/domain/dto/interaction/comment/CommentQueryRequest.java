package com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 评论列表查询请求
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CommentQueryRequest extends PageRequest implements Serializable {

    /**
     * 评论ID
     */
    private Long id;

    /**
     * 父评论ID
     */
    private Long parentId;

    /**
     * 评论内容
     */
    @NotBlank(message = "评论内容不能为空")
    private String content;

    /**
     * 资源类型
     */
    @NotBlank(message = "资源类型不能为空")
    private String targetType;

    /**
     * 资源ID
     */
    @NotNull(message = "资源ID不能为空")
    private Long targetId;

}