package com.yzh.aizhikuresourcebackend.auth;

import com.yzh.aizhikuresourcebackend.controller.UserController;
import com.yzh.aizhikuresourcebackend.domain.vo.captcha.CaptchaVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.service.CaptchaService;
import com.yzh.aizhikuresourcebackend.service.EmailService;
import com.yzh.aizhikuresourcebackend.service.SmsService;
import com.yzh.aizhikuresourcebackend.service.impl.VerifyCodeServiceImpl;
import com.yzh.aizhikuresourcebackend.utils.RateLimitUtils;
import com.yzh.aizhikuresourcebackend.utils.TrustedClientIpResolver;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验证码原子化、失败释放冷却锁、图形码限流与可信代理 IP 解析回归测试
 */
class VerifyCodeAndSecurityRegressionTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private SmsService smsService;
    private EmailService emailService;
    private RateLimitUtils rateLimitUtils;
    private VerifyCodeServiceImpl verifyCodeService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        smsService = mock(SmsService.class);
        emailService = mock(EmailService.class);
        rateLimitUtils = mock(RateLimitUtils.class);

        verifyCodeService = new VerifyCodeServiceImpl();
        ReflectionTestUtils.setField(verifyCodeService, "stringRedisTemplate", redisTemplate);
        ReflectionTestUtils.setField(verifyCodeService, "smsService", smsService);
        ReflectionTestUtils.setField(verifyCodeService, "emailService", emailService);
        ReflectionTestUtils.setField(verifyCodeService, "rateLimitUtils", rateLimitUtils);
    }

    @Test
    void cooldownContentionBlocksImmediatelyWithoutConsumingHourlyQuota() {
        when(valueOps.setIfAbsent(eq("verify:interval:phone:13800138000"), anyString(), eq(Duration.ofMinutes(1))))
                .thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> verifyCodeService.send("phone", "13800138000", "203.0.113.5"));

        assertTrue(ex.getMessage().contains("一分钟后"));
        verifyNoInteractions(rateLimitUtils, smsService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendFailureReleasesIntervalLockAndPreservesExistingCode() {
        when(valueOps.setIfAbsent(eq("verify:interval:phone:13800138000"), anyString(), eq(Duration.ofMinutes(1))))
                .thenReturn(true);
        doThrow(new BusinessException(50001, "网关超时")).when(smsService).send(eq("13800138000"), anyString());

        assertThrows(BusinessException.class,
                () -> verifyCodeService.send("phone", "13800138000", "203.0.113.5"));

        // 发送失败绝不覆盖旧验证码，且执行 Lua 释放自己持有的 60s 冷却锁
        verify(valueOps, never()).set(eq("verify:code:phone:13800138000"), anyString(), any(Duration.class));
        verify(redisTemplate, times(1)).execute(any(DefaultRedisScript.class),
                eq(List.of("verify:interval:phone:13800138000")), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void circuitBreakerOpenTranslatesToFriendlyErrorAndReleasesIntervalLock() {
        when(valueOps.setIfAbsent(eq("verify:interval:email:test@example.com"), anyString(), eq(Duration.ofMinutes(1))))
                .thenReturn(true);
        CircuitBreaker cb = CircuitBreaker.ofDefaults("email");
        cb.transitionToOpenState();
        doThrow(CallNotPermittedException.createCallNotPermittedException(cb))
                .when(emailService).send(eq("test@example.com"), anyString());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> verifyCodeService.send("email", "test@example.com", "203.0.113.5"));

        assertTrue(ex.getMessage().contains("繁忙"));
        verify(redisTemplate, times(1)).execute(any(DefaultRedisScript.class),
                eq(List.of("verify:interval:email:test@example.com")), anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void atomicLuaVerifyAndPeekEnforceExactErrorSemantics() {
        List<String> expectedKeys = List.of("verify:code:phone:13800138000", "verify:error:phone:13800138000");

        // 1) peek 传 consume="0"，返回 0 表示通过且不抛异常
        when(redisTemplate.execute(any(DefaultRedisScript.class), eq(expectedKeys),
                eq("123456"), eq("3"), eq("300"), eq("0"))).thenReturn(0L);
        assertDoesNotThrow(() -> verifyCodeService.peek("phone", "13800138000", "123456"));

        // 2) verify 传 consume="1"，返回剩余次数 2 时抛剩余次数提示
        when(redisTemplate.execute(any(DefaultRedisScript.class), eq(expectedKeys),
                eq("000000"), eq("3"), eq("300"), eq("1"))).thenReturn(2L);
        BusinessException wrong = assertThrows(BusinessException.class,
                () -> verifyCodeService.verify("phone", "13800138000", "000000"));
        assertTrue(wrong.getMessage().contains("2"));

        // 3) 返回 -2 表示达到错误上限已销毁
        when(redisTemplate.execute(any(DefaultRedisScript.class), eq(expectedKeys),
                eq("000000"), eq("3"), eq("300"), eq("1"))).thenReturn(-2L);
        BusinessException exhausted = assertThrows(BusinessException.class,
                () -> verifyCodeService.verify("phone", "13800138000", "000000"));
        assertTrue(exhausted.getMessage().contains("错误次数过多"));
    }

    @Test
    void trustedClientIpResolverRejectsSpoofedHeadersUnlessRemoteMatchesProxy() {
        TrustedClientIpResolver resolver = new TrustedClientIpResolver();

        // 默认空配置：直连伪造 XFF / X-Real-IP 一律忽略
        MockHttpServletRequest spoofed = new MockHttpServletRequest();
        spoofed.setRemoteAddr("198.51.100.77");
        spoofed.addHeader("X-Forwarded-For", "1.2.3.4");
        spoofed.addHeader("X-Real-IP", "5.6.7.8");
        assertEquals("198.51.100.77", resolver.resolve(spoofed));

        // 配置可信网关网段后：仅网关来源才读取 XFF 首个合法 IP，且拦截非法文本注入
        ReflectionTestUtils.setField(resolver, "trustedProxyRegex", "^10\\.0\\.0\\.\\d+$");
        MockHttpServletRequest behindGateway = new MockHttpServletRequest();
        behindGateway.setRemoteAddr("10.0.0.2");
        behindGateway.addHeader("X-Forwarded-For", "bad key injection, 203.0.113.9, 10.0.0.2");
        assertEquals("203.0.113.9", resolver.resolve(behindGateway));

        // 禁止通配 .*：自动退化为只信 remoteAddr
        ReflectionTestUtils.setField(resolver, "trustedProxyRegex", ".*");
        assertEquals("10.0.0.2", resolver.resolve(behindGateway));
    }

    @Test
    void captchaEndpointEnforcesIpRateLimitAndDiscardsOldKey() {
        UserController controller = new UserController();
        CaptchaService captchaService = mock(CaptchaService.class);
        TrustedClientIpResolver ipResolver = new TrustedClientIpResolver();
        RateLimitUtils limiter = mock(RateLimitUtils.class);

        ReflectionTestUtils.setField(controller, "captchaService", captchaService);
        ReflectionTestUtils.setField(controller, "trustedClientIpResolver", ipResolver);
        ReflectionTestUtils.setField(controller, "rateLimitUtils", limiter);

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("203.0.113.20");

        // 放行时：丢弃旧 key 并返回新验证码
        when(limiter.checkAllowed("rate:captcha:ip:203.0.113.20", 30, 60)).thenReturn(true);
        CaptchaVO vo = new CaptchaVO();
        vo.setCaptchaKey("new-key");
        when(captchaService.generateCaptcha()).thenReturn(vo);

        var ok = controller.getCaptcha("old-key-1", req);
        assertEquals("new-key", ok.getData().getCaptchaKey());
        verify(captchaService).discardCaptcha("old-key-1");

        // 超限时：直接拒绝且不生成图形验证码
        when(limiter.checkAllowed("rate:captcha:ip:203.0.113.20", 30, 60)).thenReturn(false);
        assertThrows(BusinessException.class, () -> controller.getCaptcha(null, req));
    }
}
