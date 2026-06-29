package com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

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
     * 根评论ID（查整棵回复树的所有后代）
     */
    private Long rootId;

    /**
     * 评论内容（模糊搜索，可选）
     */
    private String content;

    /**
     * 资源类型
     */
    private String targetType;

    /**
     * 资源ID
     */
    private Long targetId;

    /**
     * 评论用户ID
     */
    private Long commentUserId;

    /**
     * 创建时间
     */
    private Date startTime;

    private Date endTime;

    /**
     * 审核
     */
    private Integer status;          // 0=待审核 1=已通过 2=已拒绝 3=已隐藏
    private String reviewMessage;
    private Long reviewerId;
    private String reviewerName;
    private Date reviewTime;

}