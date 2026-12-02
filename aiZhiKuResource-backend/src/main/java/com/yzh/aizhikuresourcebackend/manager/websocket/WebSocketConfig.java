package com.yzh.aizhikuresourcebackend.manager.websocket;

import com.yzh.aizhikuresourcebackend.manager.websocket.interceptor.WsHandshakeInterceptor;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.support.OriginHandshakeInterceptor;

import java.util.Arrays;
import java.util.List;

/**
 * WebSocket 配置类
 * <p>
 * 注册团队空间图片协同编辑端点 `/ws/picture/edit`，并配置严格的 Origin 来源白名单与握手拦截器顺序。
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

    /**
     * 允许建立协同编辑 WebSocket 的前端来源白名单（逗号分隔，禁止配置通配符 *）
     */
    @Value("${aizhiku.websocket.picture-edit.allowed-origins:}")
    private String allowedOriginsConfig;

    private List<String> allowedOrigins = List.of();

    /**
     * 解析并校验 Origin 白名单配置（启动期 fail-fast，防止误配通配符放开跨站 WebSocket 劫持）
     */
    @PostConstruct
    public void initAllowedOrigins() {
        String raw = allowedOriginsConfig == null ? "" : allowedOriginsConfig;
        this.allowedOrigins = Arrays.stream(raw.split(","))
                .map(String::strip)
                .filter(origin -> !origin.isEmpty())
                .toList();
        if (this.allowedOrigins.stream().anyMatch(origin -> origin.contains("*"))) {
            throw new IllegalArgumentException("协同编辑 WebSocket 必须配置具体的来源地址");
        }
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(pictureEditHandler, "/ws/picture/edit")
                // Spring 默认在自定义拦截器之后才执行 Origin 校验；
                // 此处将 OriginHandshakeInterceptor 显式前置，避免非法来源提前消耗一次性票据。
                .addInterceptors(new OriginHandshakeInterceptor(allowedOrigins), wsHandshakeInterceptor)
                .setAllowedOrigins(allowedOrigins.toArray(String[]::new));
    }
}
