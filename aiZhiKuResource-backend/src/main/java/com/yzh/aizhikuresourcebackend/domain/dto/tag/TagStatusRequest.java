package com.yzh.aizhikuresourcebackend.domain.dto.tag;

import lombok.Data;

import java.io.Serializable;

/**
 * 启停用请求
 * @author yzh
 * @since 2026/7/1
 */
@Data
public class TagStatusRequest implements Serializable {
    /**
     * 分类 ID
     */
    private Long id;

    /**
     * 目标状态：0=禁用 1=启用
     */
    private Integer status;
}