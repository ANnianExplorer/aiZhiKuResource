package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeRateLimitAlgorithm;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.manager.like.LikeAdmission;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheKeys;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.manager.like.LikeRateLimitStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 点赞命令限流判定测试。
 *
 * <p>覆盖策略路由、双维度超限、Redis 异常降级、配置缺失降级，
 * 以及固定/滑动窗口 key 隔离。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikeAdmissionTest {

    private LikeRateLimitStrategy strategy;
    private LikeProperties properties;
    private LikeMetrics metrics;
    private LikeAdmission admission;

    @BeforeEach
    void setUp() {
        strategy = mock(LikeRateLimitStrategy.class);
        when(strategy.supportAlgorithm()).thenReturn(LikeRateLimitAlgorithm.SLIDING);
        properties = new LikeProperties();
        metrics = mock(LikeMetrics.class);
        admission = new LikeAdmission();
        ReflectionTestUtils.setField(admission, "rateLimitStrategies", List.of(strategy));
        ReflectionTestUtils.setField(admission, "properties", properties);
        ReflectionTestUtils.setField(admission, "metrics", metrics);
    }

    @Test
    void allowsWhenBothDimensionsPass() {
        when(strategy.tryAcquire(anyString(), anyInt(), anyInt(), anyString())).thenReturn(true);

        assertDoesNotThrow(() -> admission.check(10L, "1.1.1.1"));

        verify(strategy, times(2)).tryAcquire(anyString(), anyInt(), anyInt(), anyString());
        verify(metrics).admission("allow");
    }

    @Test
    void blocksWhenUserLimitExceeded() {
        when(strategy.tryAcquire(eq(LikeCacheKeys.rateUserSliding(10L)),
                anyInt(), anyInt(), anyString())).thenReturn(false);

        assertThrows(BusinessException.class, () -> admission.check(10L, "1.1.1.1"));

        verify(metrics).admission("block_user");
        verify(strategy, times(1)).tryAcquire(anyString(), anyInt(), anyInt(), anyString());
    }

    @Test
    void blocksWhenIpLimitExceeded() {
        when(strategy.tryAcquire(eq(LikeCacheKeys.rateUserSliding(10L)),
                anyInt(), anyInt(), anyString())).thenReturn(true);
        when(strategy.tryAcquire(eq(LikeCacheKeys.rateIpSliding("1.1.1.1")),
                anyInt(), anyInt(), anyString())).thenReturn(false);

        assertThrows(BusinessException.class, () -> admission.check(10L, "1.1.1.1"));

        verify(metrics).admission("block_ip");
        verify(strategy, times(2)).tryAcquire(anyString(), anyInt(), anyInt(), anyString());
    }

    @Test
    void redisErrorFailsOpen() {
        when(strategy.tryAcquire(anyString(), anyInt(), anyInt(), anyString()))
                .thenThrow(new RuntimeException("redis down"));

        assertDoesNotThrow(() -> admission.check(10L, "1.1.1.1"));

        verify(metrics).admission("degrade");
    }

    @Test
    void disabledSkipsRedis() {
        properties.getRateLimit().setEnabled(false);

        admission.check(10L, "1.1.1.1");

        verifyNoInteractions(strategy);
        verify(metrics).admission("disabled");
    }

    @Test
    void missingStrategyFailsOpen() {
        ReflectionTestUtils.setField(admission, "rateLimitStrategies", List.of());

        assertDoesNotThrow(() -> admission.check(10L, "1.1.1.1"));

        verify(metrics).admission("degrade");
    }

    @Test
    void nullAlgorithmFailsOpen() {
        properties.getRateLimit().setAlgorithm(null);

        assertDoesNotThrow(() -> admission.check(10L, "1.1.1.1"));

        verifyNoInteractions(strategy);
        verify(metrics).admission("degrade");
    }

    @Test
    void slidingUsesDedicatedKeySuffix() {
        when(strategy.tryAcquire(anyString(), anyInt(), anyInt(), anyString())).thenReturn(true);

        admission.check(10L, "1.1.1.1");

        verify(strategy).tryAcquire(eq(LikeCacheKeys.rateUserSliding(10L)),
                anyInt(), anyInt(), anyString());
        verify(strategy).tryAcquire(eq(LikeCacheKeys.rateIpSliding("1.1.1.1")),
                anyInt(), anyInt(), anyString());
        // 固定窗口与滑动窗口不能共用 key：String 与 ZSET 混用会 WRONGTYPE。
        assertTrue(LikeCacheKeys.rateUserSliding(10L).endsWith(":sliding"));
        assertFalse(LikeCacheKeys.rateUser(10L).endsWith(":sliding"));
    }

    @Test
    void fixedUsesLegacyKeyWithoutSuffix() {
        when(strategy.supportAlgorithm()).thenReturn(LikeRateLimitAlgorithm.FIXED);
        properties.getRateLimit().setAlgorithm(LikeRateLimitAlgorithm.FIXED);
        when(strategy.tryAcquire(anyString(), anyInt(), anyInt(), anyString())).thenReturn(true);

        admission.check(10L, "1.1.1.1");

        verify(strategy).tryAcquire(eq(LikeCacheKeys.rateUser(10L)),
                anyInt(), anyInt(), anyString());
        verify(strategy).tryAcquire(eq(LikeCacheKeys.rateIp("1.1.1.1")),
                anyInt(), anyInt(), anyString());
    }
}
