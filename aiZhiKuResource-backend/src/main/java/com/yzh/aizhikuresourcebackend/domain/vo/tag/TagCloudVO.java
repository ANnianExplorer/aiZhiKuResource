package com.yzh.aizhikuresourcebackend.domain.vo.tag;

import lombok.Data;

import java.io.Serializable;

/**
 * 标签云视图对象
 */
@Data
public class TagCloudVO implements Serializable {

    /**
     * 标签ID
     */
    private Long id;

    /**
     * 标签名称
     */
    private String name;

    /**
     * 标签颜色（HEX）
     */
    private String color;
    /**
     * 关联资源数
     */
    private Integer count;
    /**
     * 权重（1-10，用于前端标签云字号大小）
     */
    private Integer weight;

    private static final long serialVersionUID = 1L;
}