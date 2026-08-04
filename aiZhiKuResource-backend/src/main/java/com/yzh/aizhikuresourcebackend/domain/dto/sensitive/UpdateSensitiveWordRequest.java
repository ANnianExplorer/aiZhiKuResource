package com.yzh.aizhikuresourcebackend.domain.dto.sensitive;

import lombok.Data;

import java.io.Serializable;

/**
 * 更新敏感词
 *
 * @author yzh
 * @since 2026/8/4
 **/
@Data
public class UpdateSensitiveWordRequest implements Serializable {

    /**
     * 敏感词ID
     */
    private Long id;

    /**
     * 敏感词
     */
    private String word;

    /**
     * 1=直接拒绝 2=替换放行
     */
    private Integer strategy;


    private static final long serialVersionUID = 1L;
}
