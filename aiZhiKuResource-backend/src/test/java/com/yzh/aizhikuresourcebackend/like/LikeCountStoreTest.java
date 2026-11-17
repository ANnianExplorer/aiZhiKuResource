package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheKeys;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCountStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.Map;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 实时计数 Redis 原语测试。
 *
 * @author yzh
 * @since 2026/11/17
 */
@SuppressWarnings("unchecked")
class LikeCountStoreTest {

    private StringRedisTemplate template;
    private HashOperations<String, Object, Object> hash;
    private ValueOperations<String, String> value;
    private LikeCountStore store;

    @BeforeEach
    void setUp() {
        template = mock(StringRedisTemplate.class);
        hash = mock(HashOperations.class);
        value = mock(ValueOperations.class);
        when(template.opsForHash()).thenReturn(hash);
        when(template.opsForValue()).thenReturn(value);

        store = new LikeCountStore();
        ReflectionTestUtils.setField(store, "stringRedisTemplate", template);
        ReflectionTestUtils.setField(store, "metrics", mock(LikeMetrics.class));
    }

    @Test
    void getDelta_hit_returnsValue() {
        when(hash.get(LikeCacheKeys.countDelta(), "picture:1")).thenReturn("5");

        OptionalLong delta = store.getDelta("picture", 1L);

        assertTrue(delta.isPresent());
        assertEquals(5L, delta.getAsLong());
    }

    @Test
    void getDelta_miss_returnsEmpty() {
        when(hash.get(LikeCacheKeys.countDelta(), "picture:1")).thenReturn(null);

        assertFalse(store.getDelta("picture", 1L).isPresent());
    }

    @Test
    void getBase_hit_returnsValue() {
        when(value.get(LikeCacheKeys.countBase("picture", 1L))).thenReturn("10");

        OptionalLong base = store.getBase("picture", 1L);

        assertTrue(base.isPresent());
        assertEquals(10L, base.getAsLong());
    }

    @Test
    void putBaseIfAbsent_usesSetNx() {
        when(value.setIfAbsent(eq(LikeCacheKeys.countBase("picture", 1L)), eq("10"),
                any(Duration.class))).thenReturn(true);

        assertTrue(store.putBaseIfAbsent("picture", 1L, 10L, 60));
        verify(value).setIfAbsent(eq(LikeCacheKeys.countBase("picture", 1L)), eq("10"),
                any(Duration.class));
    }

    @Test
    void pendingFields_returnsHashSize() {
        when(hash.size(LikeCacheKeys.countDelta())).thenReturn(3L);

        assertEquals(3L, store.pendingFields());
    }

    @Test
    void readWal_parsesEntries() {
        when(hash.entries(LikeCacheKeys.countWal("batch-1")))
                .thenReturn(Map.of("picture:1", "5", "video:2", "-1"));

        Map<String, Long> wal = store.readWal("batch-1");

        assertEquals(5L, wal.get("picture:1"));
        assertEquals(-1L, wal.get("video:2"));
    }
}
