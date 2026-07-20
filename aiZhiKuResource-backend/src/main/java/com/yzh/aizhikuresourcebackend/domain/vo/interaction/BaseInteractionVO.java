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
    /** 资源格式（文档为 fileFormat，供前端默认封面按类型展示） */
    private String targetFileFormat;

    private static final long serialVersionUID = 1L;
}