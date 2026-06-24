package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 互动 VO
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public abstract class BaseInteractionVO implements Serializable {
    private Long id;
    private String targetType;
    private Long targetId;
    private Date createTime;
    private String targetTitle;
    private String targetThumbnail;

    private static final long serialVersionUID = 1L;
}