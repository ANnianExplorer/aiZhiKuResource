package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.manager.like.LikeClientIpResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 点赞限流客户端地址解析测试。
 */
class LikeClientIpResolverTest {

    private LikeProperties properties;

    private LikeClientIpResolver resolver;

    @BeforeEach
    void setUp() {
        properties = new LikeProperties();
        resolver = new LikeClientIpResolver();
        ReflectionTestUtils.setField(resolver, "properties", properties);
    }

    @Test
    void untrustedRemoteIgnoresForwardedHeaders() {
        MockHttpServletRequest request = request("198.51.100.7", "203.0.113.9, 10.0.0.1");

        assertEquals("198.51.100.7", resolver.resolve(request));
    }

    @Test
    void trustedProxyUsesFirstForwardedAddress() {
        properties.getRateLimit().setTrustedProxyRegex("10\\.0\\.0\\.1");
        MockHttpServletRequest request = request("10.0.0.1", "203.0.113.9, 10.0.0.1");

        assertEquals("203.0.113.9", resolver.resolve(request));
    }

    @Test
    void trustedProxyFallsBackToRealIpHeader() {
        properties.getRateLimit().setTrustedProxyRegex("10\\.0\\.0\\.1");
        MockHttpServletRequest request = request("10.0.0.1", null);
        request.addHeader("X-Real-IP", "203.0.113.10");

        assertEquals("203.0.113.10", resolver.resolve(request));
    }

    @Test
    void invalidForwardedValueFallsBackToRemote() {
        properties.getRateLimit().setTrustedProxyRegex("10\\.0\\.0\\.1");
        MockHttpServletRequest request = request("10.0.0.1", "not-an-ip");

        assertEquals("10.0.0.1", resolver.resolve(request));
    }

    @Test
    void wildcardTrustedProxyRegexIsRejected() {
        properties.getRateLimit().setTrustedProxyRegex(".*");
        MockHttpServletRequest request = request("198.51.100.7", "203.0.113.9");

        assertEquals("198.51.100.7", resolver.resolve(request));
    }

    @Test
    void loopbackIpv6IsNormalized() {
        MockHttpServletRequest request = request("0:0:0:0:0:0:0:1", null);

        assertEquals("127.0.0.1", resolver.resolve(request));
    }

    private static MockHttpServletRequest request(String remoteAddr, String forwardedFor) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        return request;
    }
}
