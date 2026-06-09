package com.yzh.aizhikuresourcebackend.utils;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.util.StringUtils;

import java.util.Arrays;

/**
 * Cookie 工具类，用于处理 RefreshToken Cookie
 *
 * @author yzh
 * @since 2026/6/1
 **/
public class CookieUtils {

    // RefreshToken Cookie 名称
    private static final String REFRESH_TOKEN_COOKIE = "refresh_token";

    // RefreshToken Cookie 只允许在刷新接口发送，减少暴露面
    private static final String REFRESH_PATH = "/api/user/refresh-token";

    /**
     * 设置 RefreshToken Cookie
     *
     * @param response HttpServletResponse
     * @param refreshToken RefreshToken
     * @param expireDays 过期时间（天）
     * @param isSecure 是否仅在 HTTPS 连接中发送（生产环境为 true，开发环境为 false）
     */
    public static void setRefreshTokenCookie(HttpServletResponse response, String refreshToken, long expireDays, boolean isSecure) {
        Cookie cookie = new Cookie(REFRESH_TOKEN_COOKIE, refreshToken);
        cookie.setHttpOnly(true); // 禁止 JS 访问，防止 XSS 攻击
//        cookie.setSecure(true); // 仅在 HTTPS 连接中发送，防止中间人攻击
        /**
         *   - Secure=true 意味着 Cookie 只会在 HTTPS 连接中发送
         *   - 你在开发环境使用的是 HTTP（localhost:9527）
         *   - 所以 RT Cookie 不会被发送到后端
         *   - 刷新 Token 时，后端无法获取 RT，返回刷新失败
         * application.yml 中的 secure 属性用于控制是否启用 Secure 标志，生产环境建议启用，开发环境可以禁用以方便调试。
         * UserController中 setRefreshTokenCookie 的地方都改为传递 cookieSecure
         *   参数。
         */
        cookie.setSecure(isSecure); // 改为 动态配置，增加了 isSecure 参数
        cookie.setPath(REFRESH_PATH); // 仅在刷新接口发送，减少暴露面
        cookie.setMaxAge((int) (expireDays * 24 * 3600)); // 设置过期时间
        response.addCookie(cookie);
    }

    /**
     * 清空 RefreshToken Cookie
     *
     * @param response HttpServletResponse
     */
    public static void clearRefreshTokenCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie(REFRESH_TOKEN_COOKIE, "");
        cookie.setHttpOnly(true);
        cookie.setPath(REFRESH_PATH);
        cookie.setMaxAge(0); // 立即过期
        response.addCookie(cookie);
    }

    /**
     * 获取 RefreshToken Cookie
     *
     * @param request HttpServletRequest
     * @return RefreshToken
     */
    public static String getRefreshToken(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        return Arrays.stream(request.getCookies())
                .filter(cookie -> REFRESH_TOKEN_COOKIE.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(StringUtils::hasText)
                .findFirst()
                .orElse(null);
    }
}