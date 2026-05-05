package com.yzh.aizhikuresourcebackend.domain.dto.spaceUser;

import lombok.Data;

import java.io.Serializable;

/**
 * 添加空间用户
 * @author yzh
 * @since 2026-05-05
 */
@Data
public class SpaceUserAddRequest implements Serializable {

    /**
     * 空间 ID
     */
    private Long spaceId;

    /**
     * 用户 ID
     */
    private Long userId;

    /**
     * 空间角色：viewer/editor/admin
     */
    private String spaceRole;

    private static final long serialVersionUID = 1L;
}