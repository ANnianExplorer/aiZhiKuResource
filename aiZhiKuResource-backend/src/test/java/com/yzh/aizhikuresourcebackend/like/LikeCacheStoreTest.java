package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 缓存值解析、开关与 Redis 异常降级的单元测试。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikeCacheStoreTest {

    private StringRedisTemplate template;
    private ValueOperations<String, String> valueOps;
    private LikeProperties properties;
    private LikeCacheStore store;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        template = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(valueOps);
        properties = new LikeProperties();
        properties.getCache().setEnabled(true);
        store = new LikeCacheStore();
        ReflectionTestUtils.setField(store, "stringRedisTemplate", template);
        ReflectionTestUtils.setField(store, "properties", properties);
        ReflectionTestUtils.setField(store, "metrics", mock(LikeMetrics.class));
    }

    @Test
    void getState_parsesVersionAndLiked() {
        when(valueOps.get(anyString())).thenReturn("7|1");
        Optional<LikeCacheStore.CachedState> state = store.getState(10L, "picture", 20001L);
        assertTrue(state.isPresent());
        assertEquals(7L, state.get().version());
        assertTrue(state.get().liked());
    }

    @Test
    void getState_invalidValue_deletesAndReturnsEmpty() {
        when(valueOps.get(anyString())).thenReturn("bad-value");
        assertTrue(store.getState(10L, "picture", 20001L).isEmpty());
        verify(template).delete(anyString());
    }

    @Test
    void redisError_failsOpen() {
        when(valueOps.get(anyString())).thenThrow(new RuntimeException("redis down"));
        assertTrue(store.getState(10L, "picture", 20001L).isEmpty());
        assertTrue(store.getCount("picture", 20001L).isEmpty());
        assertFalse(store.tryAcquireCountLease("picture", 20001L));
    }

    @Test
    void disabled_skipsRedis() {
        properties.getCache().setEnabled(false);
        assertTrue(store.getState(10L, "picture", 20001L).isEmpty());
        verifyNoInteractions(template);
    }
}
