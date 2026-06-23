package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.Data;

import java.io.Serializable;

/**
 * 资源互动状态 VO（用户查看某资源的互动状态）
 * 对应接口：GET /resource/status
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class InteractionStatusVO implements Serializable {
    /**
     * 当前用户是否已点赞
     */
    private Boolean liked;

    /**
     * 当前用户是否已收藏
     */
    private Boolean favorited;

    /**
     * 点赞总数
     */
    private Integer likeCount;

    /**
     * 收藏总数
     */
    private Integer favoriteCount;

    private static final long serialVersionUID = 1L;
}
