package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 我的收藏列表 VO（用户查看自己收藏的资源）
 * 对应接口：GET /resource/my/favorites
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MyFavoriteVO extends BaseInteractionVO implements Serializable {
    /**
     * 所属收藏夹ID
     */
    private Long folderId;

    private static final long serialVersionUID = 1L;
}