package com.yzh.aizhikuresourcebackend.manager.spaceAuth;

import cn.hutool.core.io.resource.ResourceUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.model.SpaceUserAuthConfig;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.model.SpaceUserRole;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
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
}
