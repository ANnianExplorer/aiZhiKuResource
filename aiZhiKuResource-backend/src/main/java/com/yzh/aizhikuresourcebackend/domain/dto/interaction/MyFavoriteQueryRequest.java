package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 我的收藏列表查询请求
 *
 * @author yzh
 * @since 2026/6/23
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class MyFavoriteQueryRequest extends PageRequest implements Serializable {
    /**
     * 资源类型筛选（可选）
     */
    private String targetType;

    /**
     * 收藏夹筛选（可选）
     */
    private Long folderId;

    /**
     * 搜索关键词（在资源名称/简介中模糊搜索）
     */
    private String searchText;

    private static final long serialVersionUID = 1L;
}