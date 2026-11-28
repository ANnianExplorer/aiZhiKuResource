package com.yzh.aizhikuresourcebackend.utils;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 可信代理感知的客户端 IP 解析器（全站限流与安全准入通用组件）
 *
 * <p>默认仅信任 TCP 来源地址 {@code request.getRemoteAddr()}，忽略一切转发头；
 * 仅当 TCP 来源命中配置的可信网关正则（如 {@code security.trusted-proxy-regex}）时，
 * 才依次提取 {@code X-Forwarded-For} 首个合法 IP 或 {@code X-Real-IP}。
 *
 * <p>安全保证：
 * <ul>
 *   <li>直连或未剥离外部头的环境下，攻击者伪造 {@code X-Forwarded-For}/{@code X-Real-IP} 无法绕过 IP 限流；</li>
 *   <li>严禁将正则配置为 {@code .*} 或 {@code ^.*$}（自动退化为只信 remoteAddr）；</li>
 *   <li>严格校验 IP 字面量字符集，防止恶意文本注入 Redis Key。</li>
 * </ul>
 *
 * @author yzh
 * @since 2026/11/26
 */
@Component
@Slf4j
public class TrustedClientIpResolver {

    private static final String UNKNOWN = "unknown";
    private static final String LOCALHOST_IPV6 = "0:0:0:0:0:0:0:1";
    private static final String LOCALHOST_IPV4 = "127.0.0.1";

    /** 只接受合法 IPv4/IPv6 字面量字符，避免转发头把任意文本带进 Redis key */
    private static final Pattern IP_LITERAL = Pattern.compile("^[0-9a-fA-F:.%]+$");

    @Value("${security.trusted-proxy-regex:}")
    private String trustedProxyRegex;

    private volatile String cachedRegex;

    private volatile Pattern cachedPattern;

    /**
     * 使用全局 {@code security.trusted-proxy-regex} 解析客户端真实地址。
     */
    public String resolve(HttpServletRequest request) {
        return resolve(request, currentPattern());
    }

    /**
     * 供各模块（全局安全、点赞、上传）复用的核心解析算法。
     *
     * @param request        HTTP 请求
     * @param trustedPattern 已编译的可信网关正则；为 null 时仅信任 remoteAddr
     * @return 归一化后的客户端 IP
     */
    public static String resolve(HttpServletRequest request, Pattern trustedPattern) {
        if (request == null) {
            return LOCALHOST_IPV4;
        }
        String remote = normalize(request.getRemoteAddr());
        if (trustedPattern == null || remote == null || !trustedPattern.matcher(remote).matches()) {
            return remote;
        }
        String forwarded = firstValid(request.getHeader("X-Forwarded-For"));
        if (forwarded == null) {
            forwarded = firstValid(request.getHeader("X-Real-IP"));
        }
        return forwarded == null ? remote : normalize(forwarded);
    }

    /**
     * 编译可信代理正则；空串、通配全放行或非法正则均安全退化为 null（仅信任 remoteAddr）。
     */
    public static Pattern compileTrustedPattern(String regex, String configKey) {
        if (!StringUtils.hasText(regex)) {
            return null;
        }
        if (".*".equals(regex) || "^.*$".equals(regex)) {
            log.warn("{} 不能匹配所有来源，已退化为只信任 remoteAddr", configKey);
            return null;
        }
        try {
            return Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            log.warn("{} 非法，已退化为只信任 remoteAddr: {}", configKey, regex, e);
            return null;
        }
    }

    private Pattern currentPattern() {
        String regex = this.trustedProxyRegex;
        if (!StringUtils.hasText(regex)) {
            return null;
        }
        if (regex.equals(cachedRegex)) {
            return cachedPattern;
        }
        Pattern compiled = compileTrustedPattern(regex, "security.trusted-proxy-regex");
        cachedPattern = compiled;
        cachedRegex = regex;
        return compiled;
    }

    private static String firstValid(String header) {
        if (!StringUtils.hasText(header)) {
            return null;
        }
        for (String part : header.split(",")) {
            String candidate = part.trim();
            if (StringUtils.hasText(candidate)
                    && !UNKNOWN.equalsIgnoreCase(candidate)
                    && IP_LITERAL.matcher(candidate).matches()) {
                return candidate;
            }
        }
        return null;
    }

    private static String normalize(String ip) {
        return LOCALHOST_IPV6.equals(ip) ? LOCALHOST_IPV4 : ip;
    }
}
