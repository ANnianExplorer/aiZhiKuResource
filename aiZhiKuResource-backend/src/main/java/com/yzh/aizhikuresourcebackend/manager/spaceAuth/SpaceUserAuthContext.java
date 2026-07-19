package com.yzh.aizhikuresourcebackend.manager.spaceAuth;

import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.SpaceUser;
import lombok.Data;

/**
 * SpaceUserAuthContext
 * 表示用户在特定空间内的授权上下文，包括关联的资源、空间和用户信息。
 *
 * @author yzh
 * @since 2026/5/7
 */
@Data
public class SpaceUserAuthContext {

    /**
     * 临时参数，不同请求对应的 id 可能不同
     */
    private Long id;

    /**
     * 资源类型：picture / document / video（URI 推断不到时前端可显式传）
     */
    private String targetType;

    /**
     * 资源 ID（由 id + URI 推断，或前端直接传）
     */
    private Long targetId;


//    /**
//     * 图片 ID
//     */
//    private Long pictureId;

    /**
     * 空间 ID
     */
    private Long spaceId;

    /**
     * 空间用户 ID
     */
    private Long spaceUserId;

//    /**
//     * 图片信息
//     */
//    private Picture picture;

    /**
     * 空间信息
     */
    private Space space;

    /**
     * 空间用户信息
     */
    private SpaceUser spaceUser;
}