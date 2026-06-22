package com.yzh.aizhikuresourcebackend.domain.dto.category;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 批量启停用请求
 * @author yzh
 * @since 2026/6/22
 */
@Data
public class CategoryBatchStatusRequest implements Serializable {
    /**
     * 分类 ID 列表
     */
    @NotEmpty(message = "分类ID列表不能为空")
    private List<Long> ids;

    /**
     * 目标状态：0=禁用 1=启用
     */
    @NotNull(message = "状态不能为空")
    private Integer status;
}