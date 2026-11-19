package com.yzh.aizhikuresourcebackend.manager.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 点赞限流使用的客户端地址解析。
 *
 * <p>默认只信任 TCP 来源地址，转发头一律忽略。只有来源地址命中
 * {@code like.rate-limit.trusted-proxy-regex} 时，才读取网关覆盖的
 * {@code X-Forwarded-For}（缺失时回退 {@code X-Real-IP}）。
 *
 * <p>这样直连场景不能通过伪造头绕过 IP 额度；网关场景也不会退化成
 * “所有用户共用网关 IP”。正则禁止配置为 {@code .*}。
 *
 * @author yzh
 * @since 2026/11/19
 */
@Component
@Slf4j
public class LikeClientIpResolver {

    private static final String UNKNOWN = "unknown";
    private static final String LOCALHOST_IPV6 = "0:0:0:0:0:0:0:1";
    private static final String LOCALHOST_IPV4 = "127.0.0.1";

    /** 只接受 IP 字面量字符，避免转发头把任意文本带进 Redis key。 */
    private static final Pattern IP_LITERAL = Pattern.compile("^[0-9a-fA-F:.%]+$");

    @Resource
    private LikeProperties properties;

    private volatile String cachedRegex;

    private volatile Pattern cachedPattern;

    /**
     * 解析本次请求用于限流的客户端地址。
     *
     * @param request HTTP 请求
     * @return 客户端地址；无法解析时返回 TCP 来源地址
     */
    public String resolve(HttpServletRequest request) {
        String remote = normalize(request.getRemoteAddr());
        Pattern trusted = trustedPattern();
        if (trusted == null || remote == null || !trusted.matcher(remote).matches()) {
            return remote;
        }

        String forwarded = firstValid(request.getHeader("X-Forwarded-For"));
        if (forwarded == null) {
            forwarded = firstValid(request.getHeader("X-Real-IP"));
        }
        return forwarded == null ? remote : normalize(forwarded);
    }

    /**
     * 编译并缓存可信代理正则；非法配置退化为“不信任转发头”。
     *
     * @return 正则；未配置或配置非法时返回 null
     */
    private Pattern trustedPattern() {
        String regex = properties.getRateLimit().getTrustedProxyRegex();
        if (!StringUtils.hasText(regex)) {
            return null;
        }
        if (regex.equals(cachedRegex)) {
            return cachedPattern;
        }
        if (".*".equals(regex) || "^.*$".equals(regex)) {
            cachedRegex = regex;
            cachedPattern = null;
            log.warn("like.rate-limit.trusted-proxy-regex 不能匹配所有来源，已退化为只信任 remoteAddr");
            return null;
        }
        try {
            Pattern compiled = Pattern.compile(regex);
            cachedPattern = compiled;
            cachedRegex = regex;
            return compiled;
        } catch (PatternSyntaxException e) {
            cachedPattern = null;
            cachedRegex = regex;
            log.warn("like.rate-limit.trusted-proxy-regex 非法，已退化为只信任 remoteAddr: {}", regex, e);
            return null;
        }
    }

    /**
     * 取转发头中第一个合法的 IP 字面量。
     *
     * @param header 转发头原值
     * @return 合法地址；没有时返回 null
     */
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

    /**
     * 把 IPv6 loopback 归一为 IPv4 loopback，保持与旧限流 key 一致。
     *
     * @param ip 地址
     * @return 归一后的地址
     */
    private static String normalize(String ip) {
        return LOCALHOST_IPV6.equals(ip) ? LOCALHOST_IPV4 : ip;
    }
}
