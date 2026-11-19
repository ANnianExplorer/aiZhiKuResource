package com.yzh.aizhikuresourcebackend.manager.spaceAuth;

import cn.hutool.core.io.resource.ResourceUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.domain.entity.*;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceRoleEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceTypeEnum;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.model.SpaceUserAuthConfig;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.model.SpaceUserRole;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.SpaceUserService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 空间成员权限管理类
 * 用于加载配置文件到对象，并且提供根据角色取到对应权限的方法（一些公用方法都可以放在这个里面）
 *
 * @author yzh
 * @since 2026/5/7
 **/
@Component
public class SpaceUserAuthManager {

    @Resource
    private SpaceService spaceService;

    @Resource
    private SpaceUserService spaceUserService;

    @Resource
    private UserService userService;

    public static final SpaceUserAuthConfig SPACE_USER_AUTH_CONFIG;

    static {
        // 加载权限配置文件
        String AuthJson = ResourceUtil.readUtf8Str("biz/spaceUserAuthConfig.json");
        SPACE_USER_AUTH_CONFIG = JSONUtil.toBean(AuthJson, SpaceUserAuthConfig.class);
    }


    /**
     * 根据空间成员角色获取权限
     *
     * @param spaceUserRole 角色
     * @return 权限列表
     */
    public List<String> getPermissionsByRole(String spaceUserRole) {
        return permissionsForRole(spaceUserRole);
    }

    /**
     * 根据权限配置解析角色，可用于异步消费等没有 Sa-Token 会话的场景。
     *
     * @param spaceUserRole 空间成员角色
     * @return 权限列表
     */
    public static List<String> permissionsForRole(String spaceUserRole) {
        if (StrUtil.isBlank(spaceUserRole)) {
            return List.of();
        }
        SpaceUserRole role = SPACE_USER_AUTH_CONFIG.getRoles()
                .stream()
                .filter(r -> r.getKey().equals(spaceUserRole))
                .findFirst()
                .orElse(null);
        if (ObjUtil.isNull(role)) {
            return List.of();
        }
        return role.getPermissions();
    }


    /**
     * 获取用户权限列表 针对资源详情页的权限控制，资源详情页需要同时考虑空间和资源的权限，所以需要传 authorId 参数
     *
     * @param space  空间
     * @param authorId 资源作者ID
     * @param loginUser 登录用户
     * @return 权限列表
     */
    public List<String> getPermissionList(Space space, Long authorId, User loginUser) {
        if (loginUser == null) {
            return List.of();
        }
        // 管理员权限
        List<String> ADMIN_PERMISSIONS = getPermissionsByRole(SpaceRoleEnum.ADMIN.getValue());
        // 公共图库
        if (space == null) {
            if (userService.isAdmin(loginUser) || ObjUtil.equals(authorId, loginUser.getId())) {
                return ADMIN_PERMISSIONS;
            }
            return List.of();
        }
        SpaceTypeEnum spaceTypeEnum = SpaceTypeEnum.getEnumByValue(space.getSpaceType());
        if (spaceTypeEnum == null) {
            return List.of();
        }
        // 根据空间获取对应的权限
        switch (spaceTypeEnum) {
            case PRIVATE:
                // 私有空间，仅本人或管理员有所有权限
                if (space.getUserId().equals(loginUser.getId()) || userService.isAdmin(loginUser)) {
                    return ADMIN_PERMISSIONS;
                } else {
                    return List.of();
                }
            case TEAM:
                // 团队空间，查询 SpaceUser 并获取角色和权限
                SpaceUser spaceUser = spaceUserService.lambdaQuery()
                        .eq(SpaceUser::getSpaceId, space.getId())
                        .eq(SpaceUser::getUserId, loginUser.getId())
                        .one();
                if (spaceUser == null) {
                    return List.of();
                } else {
                    return getPermissionsByRole(spaceUser.getSpaceRole());
                }
        }
        return List.of();
    }
    /**
     * 获取用户权限列表 针对空间详情页的权限控制
     *
     * @param space  空间
     * @param loginUser 登录用户
     * @return 权限列表
     */
    public List<String> getPermissionList(Space space, User loginUser) {
        if (loginUser == null) {
            return List.of();
        }
        // 管理员权限
        List<String> ADMIN_PERMISSIONS = getPermissionsByRole(SpaceRoleEnum.ADMIN.getValue());
        // 公共图库
        if (space == null) {
            if (userService.isAdmin(loginUser)) {
                return ADMIN_PERMISSIONS;
            }
            return List.of();
        }
        SpaceTypeEnum spaceTypeEnum = SpaceTypeEnum.getEnumByValue(space.getSpaceType());
        if (spaceTypeEnum == null) {
            return List.of();
        }
        // 根据空间获取对应的权限
        switch (spaceTypeEnum) {
            case PRIVATE:
                // 私有空间，仅本人或管理员有所有权限
                if (space.getUserId().equals(loginUser.getId()) || userService.isAdmin(loginUser)) {
                    return ADMIN_PERMISSIONS;
                } else {
                    return List.of();
                }
            case TEAM:
                // 团队空间，查询 SpaceUser 并获取角色和权限
                SpaceUser spaceUser = spaceUserService.lambdaQuery()
                        .eq(SpaceUser::getSpaceId, space.getId())
                        .eq(SpaceUser::getUserId, loginUser.getId())
                        .one();
                if (spaceUser == null) {
                    return List.of();
                } else {
                    return getPermissionsByRole(spaceUser.getSpaceRole());
                }
        }
        return List.of();
    }
}
