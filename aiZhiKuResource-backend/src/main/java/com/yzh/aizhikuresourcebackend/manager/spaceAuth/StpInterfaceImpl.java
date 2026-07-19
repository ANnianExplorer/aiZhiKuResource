package com.yzh.aizhikuresourcebackend.manager.spaceAuth;


import cn.dev33.satoken.stp.StpInterface;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.ReflectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.servlet.JakartaServletUtil;
import cn.hutool.http.ContentType;
import cn.hutool.http.Header;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.SpaceUser;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceRoleEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceTypeEnum;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.SpaceUserService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static com.yzh.aizhikuresourcebackend.constant.UserConstant.USER_LOGIN_STATE;

/**
 * 自定义权限加载接口实现类
 */
@Component    // 保证此类被 SpringBoot 扫描，完成 Sa-Token 的自定义权限验证扩展
public class StpInterfaceImpl implements StpInterface {

    @Value("${server.servlet.context-path}")
    private String contextPath;

    @Resource
    private UserService userService;

    @Resource
    private SpaceService spaceService;

    @Resource
    private SpaceUserService spaceUserService;

    @Resource
    private SpaceUserAuthManager spaceUserAuthManager;

    @Resource
    private ResourceRouter resourceRouter;


    /**
     * 返回一个账号所拥有的权限码集合 
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        // 1. 判断 loginType 是否是 SPACE，如果不是，那么返回空集合
        if (!StrUtil.equals(loginType, StpKit.SPACE_TYPE)) {
            return List.of();
        }
        // 2. 定义管理员的权限列表
        List<String> ADMIN_PERMISSIONS = spaceUserAuthManager.getPermissionsByRole(SpaceRoleEnum.ADMIN.getValue());
        // 3. 获取当前请求的上下文对象
        SpaceUserAuthContext authContext = getAuthContextByRequest();
        // 如果上下文全为空，那么就是说明是公共图库，返回管理员的权限
        boolean allFieldsNull = isAllFieldsNull(authContext);
        if (allFieldsNull) {
            // 不是赋予真实管理员身份，而是返回管理员权限集合作为公共图库场景的默认可用权限
            // 在公共图库中访问，那么默认是赋予管理员权限的，因为公共图库的权限控制比较特殊，
            // 只有两种情况：要么是自己的资源，要么是别人的资源；对于自己的资源，拥有管理员权限；
            // 对于别人的资源，仅有查看权限；
            // 因此在没有任何上下文信息的情况下，默认赋予管理员权限，来保证用户能够访问自己的资源，
            // 同时在后续的权限校验中会根据资源所属用户和当前登录用户的关系来决定最终的权限效果
            return ADMIN_PERMISSIONS;
        }
        // 4. 判断是否登录
        User loginUser
                = (User) StpKit.SPACE.getSessionByLoginId(loginId).get(USER_LOGIN_STATE);
        if (ObjUtil.isNull(loginUser)) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "请先登录");
        }
        // 用户已登录
        Long userId = loginUser.getId();
        // 5. 优先根据 spaceUser 的 spaceRole 判断权限
        SpaceUser spaceUser = authContext.getSpaceUser();
        if (ObjUtil.isNotNull(spaceUser) && spaceUser.getSpaceRole() != null) {
            return spaceUserAuthManager.getPermissionsByRole(spaceUser.getSpaceRole());
        }
        // 6. 其次根据 spaceUserId 判断权限
        if (ObjUtil.isNotNull(authContext.getSpaceUserId())) {
            spaceUser = spaceUserService.getById(authContext.getSpaceUserId());
            if (spaceUser == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "空间成员不存在");
            }
            // 取出当前登录用户对应的 spaceUser 记录
            SpaceUser loginSpaceUser = spaceUserService.lambdaQuery()
                    .eq(SpaceUser::getSpaceId, spaceUser.getSpaceId())
                    .eq(SpaceUser::getUserId, userId)
                    .one();
            // 如果当前登录用户对应的 spaceUser 记录不存在，那么返回空集合；如果存在，那么根据 spaceRole 获取权限列表并返回
            if (loginSpaceUser == null) {
                return List.of();
            }
            return spaceUserAuthManager.getPermissionsByRole(loginSpaceUser.getSpaceRole());
        }
        // 7. 如果没有 spaceUserId ，根据 spaceId 或 targetType + targetId 判断权限
        Long spaceId = authContext.getSpaceId();
        // 7.1 上下文中没有spaceId
        if (ObjUtil.isNull(spaceId)) {

            /**
             * 改造：不再使用 pictureId 字段，而是使用 targetType + targetId 来获取资源信息
             */
            String targetType = authContext.getTargetType();
            Long targetId = authContext.getTargetId();

            if (StrUtil.isBlank(targetType) || ObjUtil.isNull(targetId)) {
                return ADMIN_PERMISSIONS; // 公共库默认策略不变
            }
            ResourceInfo resource = resourceRouter.getResourceInfo(targetType, targetId);
            if (resource == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "资源不存在");
            }
            // 资源不为空，拿到资源所属空间 id
            spaceId = resource.getSpaceId();
            // 资源所属空间 id 为空，公共资源
            if (ObjUtil.isNull(spaceId)) {
                // 必须是自己的资源，或者管理员才能有全部权限
                if (ObjUtil.equals(resource.getAuthorId(), userId) || userService.isAdmin(loginUser)) {
                    return ADMIN_PERMISSIONS;
                } else {
                    // 不是自己的资源，仅可查看
                    return Collections.singletonList(SpaceUserPermissionConstant.RESOURCE_VIEW);
                }
            }
        }
        // 上下文中有spaceId
        Space space = spaceService.getById(spaceId);
        if (ObjUtil.isNull(space)) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        }
        // 空间存在，要看是私有空间还是团队空间
        // 根据spaceType来判断
        if (space.getSpaceType().equals(SpaceTypeEnum.PRIVATE.getValue())) {
            // 私有空间，必须是当前登录用户或者管理员才能有全部权限
            if (space.getUserId().equals(userId) || userService.isAdmin(loginUser)) {
                return ADMIN_PERMISSIONS;
            } else {
                return List.of();
            }
        } else {
            // 团队空间，根据 spaceUserId 获取权限
            // 查询匹配
            spaceUser = spaceUserService.lambdaQuery()
                    .eq(SpaceUser::getSpaceId, spaceId)
                    .eq(SpaceUser::getUserId, userId)
                    .one();
            if (ObjUtil.isNull(spaceUser)) {
                // 没有匹配的 spaceUser 记录，说明当前登录用户不是团队成员，没有权限
                return List.of();
            }
            // 有匹配的 spaceUser 记录，根据 spaceRole 获取权限列表并返回
            return spaceUserAuthManager.getPermissionsByRole(spaceUser.getSpaceRole());
        }
    }

    /**
     * 返回一个账号所拥有的角色标识集合 (权限与角色可分开校验)
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        // 本 list 仅做模拟，实际项目中要根据具体业务逻辑来查询角色
        return List.of();
    }

    /**
     * 从请求中获取上下文对象
     */
    private SpaceUserAuthContext getAuthContextByRequest() {
        // 从请求中获取上下文对象，通过 RequestContextHolder 获取当前请求的 RequestAttributes 对象，
        // 转换为 ServletRequestAttributes 对象，然后调用 getRequest() 方法获取 HttpServletRequest 对象
        // 原因是 SpringBoot 默认的 RequestAttributes 是 ServletRequestAttributes
        HttpServletRequest request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();

        // 获取请求头中的 Content-Type，判断请求体的格式，如果是 JSON 格式，则从请求体中获取参数并转换为 SpaceUserAuthContext 对象；
        // 如果不是 JSON 格式，则从请求参数中获取参数并转换为 SpaceUserAuthContext 对象
        String contentType = request.getHeader(Header.CONTENT_TYPE.getValue());
        SpaceUserAuthContext authRequest;
        // 兼容 get 和 post 操作
//        if (ContentType.JSON.getValue().equals(contentType)) {
        // Content-Type 通常会携带 charset=UTF-8 等附加参数，因此不能用 equals() 精确比较，而应该用 contains() 判断是否包含 application/json
        if (StrUtil.containsIgnoreCase(contentType, ContentType.JSON.getValue())) {
            String body = JakartaServletUtil.getBody(request);

            // body 为空时，返回空对象，避免 JSONUtil.toBean 报错
            if (StrUtil.isBlank(body)) {
                return new SpaceUserAuthContext();
            }

            // 能直接转为对象的原因是 JSON 映射对象时，JSONUtil.toBean() 方法会自动将 JSON 字段名映射为对象属性名，例如 "id" 映射为 "id" 属性
            // 不要求 body 里 必须全部都有 --->  JSON 可以只传部分字段
            // 但真正要求的是 JSON 的字段名要能对应上 Java Bean 属性名
            authRequest = JSONUtil.toBean(body, SpaceUserAuthContext.class);
        } else {
            // 获取非 JSON 请求参数并转换为 SpaceUserAuthContext 对象，JakartaServletUtil.getParamMap() 方法会将请求参数解析为一个 Map<String, String> 对象，其中键是参数名，值是参数值
            // /test?id=1&spaceId=100  ---->  Map<String, String> paramMap = {"id": "1", "spaceId": "100"}
            // BeanUtil.toBean() 会把请求参数 Map 中“同名 key”的值自动转换并注入到 Java Bean 对象中，缺少的字段默认是 null
            Map<String, String> paramMap = JakartaServletUtil.getParamMap(request);
            authRequest = BeanUtil.toBean(paramMap, SpaceUserAuthContext.class);
        }
        // 根据请求路径区分 id 字段的含义
        Long id = authRequest.getId();
        if (ObjUtil.isNotNull(id)) {
            String requestUri = request.getRequestURI();
            String partUri = requestUri.replace(contextPath + "/", "");
            String moduleName = StrUtil.subBefore(partUri, "/", false);
            switch (moduleName) {
                case "picture"   -> { authRequest.setTargetType("picture");   authRequest.setTargetId(id); }
                case "document"  -> { authRequest.setTargetType("document");  authRequest.setTargetId(id); }
                case "video"     -> { authRequest.setTargetType("video");     authRequest.setTargetId(id); }
                case "spaceUser" -> authRequest.setSpaceUserId(id);
                case "space"     -> authRequest.setSpaceId(id);
                default -> { /* tag 等无 id 语义的路径，忽略 */ }
            }
        }
        // 兼容请求体使用 pictureId 字段（如 AI 扩图），而非 id / targetId
        fillTargetFromLegacyPictureId(authRequest, request);
        return authRequest;
    }

    /**
     * 兼容历史字段 pictureId（部分 DTO 仍使用 pictureId 而非 id）
     */
    private void fillTargetFromLegacyPictureId(SpaceUserAuthContext authRequest, HttpServletRequest request) {
        if (StrUtil.isNotBlank(authRequest.getTargetType()) && ObjUtil.isNotNull(authRequest.getTargetId())) {
            return;
        }
        String partUri = request.getRequestURI().replace(contextPath + "/", "");
        if (!StrUtil.startWith(partUri, "picture")) {
            return;
        }
        Long pictureId = null;
        String contentType = request.getHeader(Header.CONTENT_TYPE.getValue());
        if (StrUtil.containsIgnoreCase(contentType, ContentType.JSON.getValue())) {
            String body = JakartaServletUtil.getBody(request);
            if (StrUtil.isNotBlank(body) && JSONUtil.isTypeJSON(body)) {
                JSONObject jsonObject = JSONUtil.parseObj(body);
                pictureId = jsonObject.getLong("pictureId");
            }
        } else {
            String pictureIdStr = JakartaServletUtil.getParamMap(request).get("pictureId");
            if (StrUtil.isNotBlank(pictureIdStr)) {
                pictureId = Long.valueOf(pictureIdStr);
            }
        }
        if (ObjUtil.isNotNull(pictureId)) {
            authRequest.setTargetType("picture");
            authRequest.setTargetId(pictureId);
        }
    }

    /**
     * 判断所有字段是否为空
     * 通过反射获取字段值并判断是否所有字段都为空（.allMatch），如果对象本身为 null，也视为所有字段都为空
     */
    private boolean isAllFieldsNull(Object object) {
        if (object == null) {
            return true; // 对象本身为空
        }
        // 获取所有字段并判断是否所有字段都为空
        return Arrays.stream(ReflectUtil.getFields(object.getClass()))
                // 获取字段值
                .map(field -> ReflectUtil.getFieldValue(object, field))
                // 检查是否所有字段都为空
                .allMatch(ObjectUtil::isEmpty);
    }
}