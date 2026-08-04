package com.yzh.aizhikuresourcebackend.domain.dto.sensitive;

import lombok.Data;

import java.io.Serializable;

/**
 * 新增敏感词
 *
 * @author yzh
 * @since 2026/8/4
 **/
@Data
public class AddSensitiveWordRequest implements Serializable {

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
