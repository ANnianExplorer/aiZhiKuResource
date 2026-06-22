package com.yzh.aizhikuresourcebackend.domain.dto.category;

import lombok.Data;

import java.io.Serializable;

/**
 * 启停用请求
 * @author yzh
 * @since 2026/6/22
 */
@Data
public class CategoryStatusRequest implements Serializable {
    /**
     * 分类 ID
     */
    private Long id;

    /**
     * 目标状态：0=禁用 1=启用
     */
    private Integer status;
}