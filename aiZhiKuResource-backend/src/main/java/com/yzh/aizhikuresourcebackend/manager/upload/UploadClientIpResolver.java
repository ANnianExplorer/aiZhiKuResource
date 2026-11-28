package com.yzh.aizhikuresourcebackend.manager.upload;

import com.yzh.aizhikuresourcebackend.config.ResourceAdmissionProperties;
import com.yzh.aizhikuresourcebackend.utils.TrustedClientIpResolver;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

/**
 * 上传限流使用的客户端地址解析（读取 {@code upload-admission.rate-limit.trusted-proxy-regex}，底层复用 {@link TrustedClientIpResolver}）。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Component
public class UploadClientIpResolver {

    @Resource
    private ResourceAdmissionProperties properties;

    private volatile String cachedRegex;

    private volatile Pattern cachedPattern;

    /**
     * 解析本次请求用于限流的客户端地址。
     */
    public String resolve(HttpServletRequest request) {
        return TrustedClientIpResolver.resolve(request, trustedPattern());
    }

    private Pattern trustedPattern() {
        String regex = properties.getRateLimit().getTrustedProxyRegex();
        if (!StringUtils.hasText(regex)) {
            return null;
        }
        if (regex.equals(cachedRegex)) {
            return cachedPattern;
        }
        Pattern compiled = TrustedClientIpResolver.compileTrustedPattern(
                regex, "upload-admission.rate-limit.trusted-proxy-regex");
        cachedPattern = compiled;
        cachedRegex = regex;
        return compiled;
    }
}
