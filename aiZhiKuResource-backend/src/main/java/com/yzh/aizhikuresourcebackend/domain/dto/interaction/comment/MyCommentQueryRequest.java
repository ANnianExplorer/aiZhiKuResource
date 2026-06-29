package com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * "我的评论"查询请求
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MyCommentQueryRequest extends PageRequest implements Serializable {

    /**
     * 资源类型（可选，不填查全部）
     */
    private String targetType;

    /**
     * 开始时间
     */
    private Date startTime;

    /**
     * 结束时间
     */
    private Date endTime;

    private static final long serialVersionUID = 1L;
}
