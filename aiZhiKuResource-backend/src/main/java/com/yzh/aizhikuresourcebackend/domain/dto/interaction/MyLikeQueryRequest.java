package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 我的点赞历史查询请求
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class MyLikeQueryRequest extends PageRequest implements Serializable {

    /**
     * 搜索 关键词（可选）
     */
    private String searchText;

    /**
     * 资源类型筛选（可选）
     */
    private String targetType;

    private static final long serialVersionUID = 1L;
}