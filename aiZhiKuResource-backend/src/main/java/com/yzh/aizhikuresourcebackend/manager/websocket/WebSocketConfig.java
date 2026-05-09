package com.yzh.aizhikuresourcebackend.manager.websocket;

import com.yzh.aizhikuresourcebackend.manager.websocket.interceptor.WsHandshakeInterceptor;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * websocket 配置
 * 用于注册 websocket 处理器和拦截器
 *
 * @author yzh
 * @since 2026/5/8
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    @Resource
    private PictureEditHandler pictureEditHandler;

    @Resource
    private WsHandshakeInterceptor wsHandshakeInterceptor;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // websocket
        // 前端就可以通过 WebSocket 连接项目启动端口的 `/ws/picture/edit` 路径了
        registry.addHandler(pictureEditHandler, "/ws/picture/edit") // 绑定处理器，指定处理器路径，提供给客户端访问
                .addInterceptors(wsHandshakeInterceptor)
                .setAllowedOrigins("*"); // 允许跨域访问，生产环境中可以根据需要进行调整，例如只允许特定域名访问
    }
}