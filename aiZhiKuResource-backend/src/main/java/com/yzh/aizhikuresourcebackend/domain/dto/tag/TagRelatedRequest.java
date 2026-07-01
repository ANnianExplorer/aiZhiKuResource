package com.yzh.aizhikuresourcebackend.domain.dto.tag;

import lombok.Data;

import java.io.Serializable;

/**
 * 查询 标签联想 请求
 */
@Data
public class TagRelatedRequest implements Serializable {

    /**
     * id
     */
    private Long tagId;
    
    /**
     * 标签数量限制
     */
    private Integer limit;

    private static final long serialVersionUID = 1L;
}