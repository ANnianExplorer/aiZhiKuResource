package com.yzh.aizhikuresourcebackend.utils;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Arrays;

/**
 * IP 地址工具类（仅限非安全展示/日志场景使用）
 *
 * <p>⚠️ 安全警告：本类无条件读取转发头（{@code X-Real-IP}/{@code X-Forwarded-For}），
 * 在直连或未剥离外部头的网关下可被客户端请求头伪造。
 * <b>所有涉及限流、防刷、配额准入的安全场景请统一使用 {@link TrustedClientIpResolver}！</b>
 *
 * @author yzh
 * @since 2026/6/9
 * @deprecated 限流与安全准入请改用 {@link TrustedClientIpResolver}
 */
@Deprecated
public class IpUtils {

    private static final String UNKNOWN = "unknown";
    private static final String LOCALHOST_IPV6 = "0:0:0:0:0:0:0:1";
    private static final String LOCALHOST_IPV4 = "127.0.0.1";

    /**
     * 需要尝试的 Header 列表（按优先级排序）
     * 注意：X-Real-IP 放在最前面，因为它是 Nginx 设置的，不可伪造
     */
    private static final String[] HEADERS_TO_TRY = {
            "X-Real-IP",           // Nginx 设置，不可伪造（最安全）
            "X-Forwarded-For",     // 可伪造，但兼容性好
            "Proxy-Client-IP",     // 可伪造
            "WL-Proxy-Client-IP",  // 可伪造
            "HTTP_CLIENT_IP",      // 可伪造
            "HTTP_X_FORWARDED_FOR" // 可伪造
    };

    /**
     * 获取客户端真实 IP 地址（Lambda 风格）
     * <p>
     *      * 优先级：
     *      * 1. X-Real-IP（Nginx 设置，不可伪造）
     *      * 2. X-Forwarded-For（可能被伪造，但兼容性好）
     *      * 3. 其他代理 Header
     *      * 4. getRemoteAddr()（最安全）
     *      *
     * </p>
     * @param request HttpServletRequest
     * @return 客户端真实 IP
     */
    public static String getClientIp(HttpServletRequest request) {
        return Arrays.stream(HEADERS_TO_TRY)
                .map(request::getHeader)
                .filter(IpUtils::isValidIp)
                .map(IpUtils::extractFirstIp)
                .findFirst()
                .orElseGet(() -> normalizeLocalhost(request.getRemoteAddr()));
    }

    /**
     * 获取客户端真实 IP 地址（简化版，只使用最安全的方式）
     *
     * 优先级：
     * 1. X-Real-IP（Nginx 设置，不可伪造）
     * 2. getRemoteAddr()（最安全）
     *
     * @param request HttpServletRequest
     * @return 客户端真实 IP
     */
    public static String getClientIpSimple(HttpServletRequest request) {
        return Arrays.stream(new String[]{"X-Real-IP"})
                .map(request::getHeader)
                .filter(IpUtils::isValidIp)
                .findFirst()
                .orElseGet(() -> normalizeLocalhost(request.getRemoteAddr()));
    }

    /**
     * 判断 IP 是否有效
     *
     * @param ip IP 地址
     * @return 是否有效
     */
    private static boolean isValidIp(String ip) {
        return ip != null && !ip.isEmpty() && !UNKNOWN.equalsIgnoreCase(ip);
    }

    /**
     * 从多个 IP 中提取第一个（处理多级代理情况）
     *
     * 例如："203.0.113.195, 198.51.100.1" -> "203.0.113.195"
     *
     * @param ip IP 地址（可能包含多个，用逗号分隔）
     * @return 第一个 IP
     */
    private static String extractFirstIp(String ip) {
        if (ip != null && ip.contains(",")) {
            return ip.split(",")[0].trim();
        }
        return ip;
    }

    /**
     * 处理本地 IPv6 地址，转换为 IPv4
     *
     * @param ip IP 地址
     * @return 处理后的 IP
     */
    private static String normalizeLocalhost(String ip) {
        if (LOCALHOST_IPV6.equals(ip)) {
            return LOCALHOST_IPV4;
        }
        return ip;
    }
}
