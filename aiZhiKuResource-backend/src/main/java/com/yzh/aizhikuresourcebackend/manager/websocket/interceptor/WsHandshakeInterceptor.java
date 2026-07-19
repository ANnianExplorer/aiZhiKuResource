package com.yzh.aizhikuresourcebackend.manager.websocket.interceptor;

import cn.hutool.core.util.ObjUtil;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceRoleEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceTypeEnum;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.SpaceUserAuthManager;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.List;
import java.util.Map;

/**
 * WebSocket的连接校验拦截器
 * 在WebSocket连接建立之前，可以通过实现HandshakeInterceptor接口来进行连接的校验，例如验证用户身份、检查请求参数等。
 * 由于 HTTP 和 WebSocket 的不同，我们不能在后续收到前端消息时直接从request对象中获取到登录用户信息
 * 因此也需要通过 WebSocket 的拦截器来获取用户信息，为即将建立的 WebSocket 会话指定一些属性，比如登录用户信息，资源id等（暂时是pictureId）
 *
 * @author yzh
 * @since 2026/5/9
 **/
@Component
@Slf4j
public class WsHandshakeInterceptor implements HandshakeInterceptor {

    @Resource
    private UserService userService;

    @Resource
    private PictureService pictureService;

    @Resource
    private SpaceService spaceService;

    @Resource
    private SpaceUserAuthManager spaceUserAuthManager;

    /**
     * WebSocket连接建立之前，可以通过实现HandshakeInterceptor接口的beforeHandshake方法来处理连接前的逻辑，例如验证用户身份、检查请求参数等。
     *
     * @param request    请求
     * @param response   响应
     * @param wsHandler  处理器
     * @param attributes 属性，可以用于存储连接信息，例如登录用户信息，资源id等
     * @return true 表示继续处理连接，false 表示拒绝连接
     */
    @Override
    public boolean beforeHandshake(
            @NotNull ServerHttpRequest request,
            @NotNull ServerHttpResponse response,
            @NotNull WebSocketHandler wsHandler,
            @NotNull Map<String, Object> attributes) {
        // 这里在 SpringBoot中 需要的是从 HttpServletRequest 中获取参数，而不是 ServerHttpRequest
        // 1. 因此需要将 ServerHttpRequest 转换为 HttpServletRequest
        if (request instanceof ServletServerHttpRequest) {
            // 如果是 ServletServerHttpRequest 类型，则可以直接获取 HttpServletRequest 对象
            HttpServletRequest httpServletRequest = ((ServletServerHttpRequest) request).getServletRequest();
            // 2. 获取到登录用户信息
            User currentUser = userService.getCurrentUser(httpServletRequest);
            if (ObjUtil.isEmpty(currentUser)) {
                log.error("用户未登录，无法建立 WebSocket 连接");
                return false;
            }
            // 3. 校验picture
            String pictureIdStr = httpServletRequest.getParameter("pictureId");
            if (ObjUtil.isEmpty(pictureIdStr)) {
                log.error("请求参数 pictureId 为空，无法建立 WebSocket 连接");
                return false;
            }
            Long pictureId = Long.valueOf(pictureIdStr);
            Picture picture = pictureService.getById(pictureId);
            if (ObjUtil.isEmpty(picture)) {
                log.error("图片不存在，无法建立 WebSocket 连接");
                return false;
            }
            // 4. 检验space
            Long spaceId = picture.getSpaceId();
            Space space = null;
            if (spaceId != null) {
                // 5. 判断是否是团队空间
                space = spaceService.getById(spaceId);
                if (ObjUtil.isEmpty(space)) {
                    log.error("空间不存在，无法建立 WebSocket 连接");
                    return false;
                }
                if (!ObjUtil.equals(space.getSpaceType(), SpaceTypeEnum.TEAM.getValue())) {
                    log.info("不是团队空间，拒绝握手");
                    return false;
                }
            }
            // 6. 校验空间权限
            // 必须具备编辑权限才可以访问，建立WebSocket连接
            List<String> permissionList = spaceUserAuthManager.getPermissionList(space, currentUser);
            if (!permissionList.contains(SpaceUserPermissionConstant.RESOURCE_EDIT)) {
                log.info("用户没有编辑权限，拒绝握手");
                return false;
            }
            // 7. 设置 WebSocket 会话属性
            attributes.put("user", currentUser);
            attributes.put("userId", currentUser.getId());
            attributes.put("pictureId", pictureId);
        }
        return true;
    }

    /**
     * WebSocket连接建立成功后，可以通过实现HandshakeInterceptor接口的afterHandshake方法来处理连接成功后的逻辑，例如记录日志、发送欢迎消息等。
     *
     * @param request   请求
     * @param response  响应
     * @param wsHandler 处理器
     * @param exception 异常
     */
    @Override
    public void afterHandshake(
            @NotNull ServerHttpRequest request,
            @NotNull ServerHttpResponse response,
            @NotNull WebSocketHandler wsHandler,
            Exception exception) {

    }
}
