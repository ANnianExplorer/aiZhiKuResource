package com.yzh.aizhikuresourcebackend.manager.upload;

import com.yzh.aizhikuresourcebackend.config.ResourceAdmissionProperties;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 上传限流使用的客户端地址解析。
 *
 * <p>默认只信任 TCP 来源地址；只有来源地址命中
 * {@code upload-admission.rate-limit.trusted-proxy-regex} 时，才读取网关覆盖的
 * {@code X-Forwarded-For}（缺失时回退 {@code X-Real-IP}）。
 *
 * <p>本类刻意与 {@code manager.like.LikeClientIpResolver} 保持独立副本：
 * 两个模块属于不同发布批次，避免修改点赞模块带来耦合风险。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Component
@Slf4j
public class UploadClientIpResolver {

    private static final String UNKNOWN = "unknown";
    private static final String LOCALHOST_IPV6 = "0:0:0:0:0:0:0:1";
    private static final String LOCALHOST_IPV4 = "127.0.0.1";

    /** 只接受 IP 字面量字符，避免转发头把任意文本带进 Redis key。 */
    private static final Pattern IP_LITERAL = Pattern.compile("^[0-9a-fA-F:.%]+$");

    @Resource
    private ResourceAdmissionProperties properties;

    private volatile String cachedRegex;

    private volatile Pattern cachedPattern;

    /**
     * 解析本次请求用于限流的客户端地址。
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
            log.warn("upload-admission.rate-limit.trusted-proxy-regex 不能匹配所有来源，已退化为只信任 remoteAddr");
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
            log.warn("upload-admission.rate-limit.trusted-proxy-regex 非法，已退化为只信任 remoteAddr: {}", regex, e);
            return null;
        }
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
