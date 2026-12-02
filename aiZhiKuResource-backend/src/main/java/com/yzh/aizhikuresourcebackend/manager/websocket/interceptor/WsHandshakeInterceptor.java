package com.yzh.aizhikuresourcebackend.manager.websocket.interceptor;

import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.manager.websocket.PictureEditTicketService;
import com.yzh.aizhikuresourcebackend.manager.websocket.PictureEditTicketService.TicketClaims;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * WebSocket 握手校验拦截器
 * <p>
 * 负责在 WebSocket 协议升级前原子消费一次性协同编辑票据，校验用户有效性与非封禁状态，
 * 并将票据绑定的 user、userId、pictureId 写入 WebSocketSession 属性中，
 * 供后续跨线程（WebSocket I/O 线程 / Disruptor 消费线程）处理消息时直接读取。
 *
 * @author yzh
 * @since 2026/5/9
 */
@Component
@Slf4j
public class WsHandshakeInterceptor implements HandshakeInterceptor {

    @Resource
    private PictureEditTicketService pictureEditTicketService;

    @Resource
    private UserService userService;

    /**
     * WebSocket 握手前校验：消费一次性票据并绑定会话身份与图片房间
     *
     * @param request    握手请求
     * @param response   握手响应
     * @param wsHandler  目标 WebSocket 处理器
     * @param attributes WebSocket 会话属性容器
     * @return true 表示校验通过允许升级连接，false 表示拒绝握手
     */
    @Override
    public boolean beforeHandshake(
            @NotNull ServerHttpRequest request,
            @NotNull ServerHttpResponse response,
            @NotNull WebSocketHandler wsHandler,
            @NotNull Map<String, Object> attributes) {
        // 1. 转换为 Servlet 请求以读取查询参数中的一次性票据
        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return false;
        }
        try {
            // 2. 原子消费一次性票据（仅信任票据绑定的 userId 与 pictureId，忽略客户端传来的其他房间参数）
            String ticket = servletRequest.getServletRequest().getParameter("ticket");
            TicketClaims claims = pictureEditTicketService.consume(ticket);
            if (claims == null) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            // 3. 回查用户最新状态，拦截不存在或已被封禁的账号（防止签票到握手 30s 窗口内被封禁）
            User currentUser = userService.getById(claims.userId());
            if (currentUser == null || UserEnums.BAN.getValue().equals(currentUser.getUserRole())) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            // 4. 绑定会话属性，后续帧处理与 Disruptor 消费不再依赖 ThreadLocal(UserContext)
            attributes.put("user", currentUser);
            attributes.put("userId", claims.userId());
            attributes.put("pictureId", claims.pictureId());
            return true;
        } catch (DataAccessException e) {
            log.warn("协同编辑握手暂不可用 ({})", e.getClass().getSimpleName());
            response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            return false;
        }
    }

    /**
     * WebSocket 握手完成后回调
     *
     * @param request   握手请求
     * @param response  握手响应
     * @param wsHandler 目标 WebSocket 处理器
     * @param exception 握手阶段异常（若有）
     */
    @Override
    public void afterHandshake(
            @NotNull ServerHttpRequest request,
            @NotNull ServerHttpResponse response,
            @NotNull WebSocketHandler wsHandler,
            Exception exception) {
    }
}
