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
     */
    public static void setRefreshTokenCookie(HttpServletResponse response, String refreshToken, long expireDays) {
        Cookie cookie = new Cookie(REFRESH_TOKEN_COOKIE, refreshToken);
        cookie.setHttpOnly(true); // 禁止 JS 访问，防止 XSS 攻击
        cookie.setSecure(true); // 仅在 HTTPS 连接中发送，防止中间人攻击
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