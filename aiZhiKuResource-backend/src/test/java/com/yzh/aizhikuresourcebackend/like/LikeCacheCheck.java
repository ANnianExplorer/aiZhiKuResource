package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheKeys;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 真实 Redis 的缓存语义检查（非 JUnit，避免 CI 无 Redis 时失败）。
 *
 * <p>验证三件事：版本单调写穿、TTL 生效、回源租约互斥。
 * 只使用测试专用 targetId，结束后删除全部 key。
 *
 * @author yzh
 * @since 2026/11/17
 */
public class LikeCacheCheck {

    private static final String TYPE = "picture";
    private static final long TARGET_ID = 999_999_917L;
    private static final long USER_ID = 999_999_918L;

    private static int pass;
    private static int fail;

    /**
     * 入口：连接本机 Redis 并跑 9 条语义断言。
     *
     * @param args 未使用
     */
    public static void main(String[] args) {
        LettuceConnectionFactory factory = new LettuceConnectionFactory("127.0.0.1", 6379);
        factory.afterPropertiesSet();
        try {
            StringRedisTemplate template = new StringRedisTemplate(factory);
            template.afterPropertiesSet();
            LikeProperties properties = new LikeProperties();
            properties.getCache().setEnabled(true);
            properties.getCache().setStateJitterSeconds(0);
            properties.getCache().setCountJitterSeconds(0);
            LikeCacheStore store = new LikeCacheStore();
            ReflectionTestUtils.setField(store, "stringRedisTemplate", template);
            ReflectionTestUtils.setField(store, "properties", properties);
            ReflectionTestUtils.setField(store, "metrics", metricsOf(new SimpleMeterRegistry()));

            store.putState(USER_ID, TYPE, TARGET_ID, 5L, true);
            assertTrue("v5 写入后可读", store.getState(USER_ID, TYPE, TARGET_ID)
                    .map(s -> s.version() == 5L && s.liked()).orElse(false));

            store.putState(USER_ID, TYPE, TARGET_ID, 3L, false);
            assertTrue("旧版本 v3 不能覆盖 v5", store.getState(USER_ID, TYPE, TARGET_ID)
                    .map(s -> s.version() == 5L && s.liked()).orElse(false));

            store.putState(USER_ID, TYPE, TARGET_ID, 7L, false);
            assertTrue("新版本 v7 可以覆盖 v5", store.getState(USER_ID, TYPE, TARGET_ID)
                    .map(s -> s.version() == 7L && !s.liked()).orElse(false));

            Long stateTtl = template.getExpire(LikeCacheKeys.state(TYPE, TARGET_ID, USER_ID));
            assertTrue("状态 key TTL 在 1~300 秒", stateTtl != null && stateTtl > 0 && stateTtl <= 300);

            store.putCount(TYPE, TARGET_ID, 9L);
            assertTrue("计数回填后可读", store.getCount(TYPE, TARGET_ID).orElse(-1) == 9L);
            Long countTtl = template.getExpire(LikeCacheKeys.count(TYPE, TARGET_ID));
            assertTrue("计数 key TTL 在 1~30 秒", countTtl != null && countTtl > 0 && countTtl <= 30);

            assertTrue("第一次抢租约成功", store.tryAcquireCountLease(TYPE, TARGET_ID));
            assertTrue("租约未释放时第二次失败", !store.tryAcquireCountLease(TYPE, TARGET_ID));
            Thread.sleep(2200);
            assertTrue("租约过期后可再次获取", store.tryAcquireCountLease(TYPE, TARGET_ID));

            cleanup(template);
            System.out.println("TOTAL_PASS=" + pass + " TOTAL_FAIL=" + fail);
            if (fail > 0) {
                System.exit(1);
            }
        } catch (Exception e) {
            System.out.println("FAIL unexpected=" + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        } finally {
            cleanup(factory);
            factory.destroy();
        }
    }

    /**
     * 构造一个只用于检查的指标出口。
     *
     * @param registry 简单注册表
     * @return 指标组件
     */
    private static LikeMetrics metricsOf(SimpleMeterRegistry registry) {
        LikeMetrics metrics = new LikeMetrics();
        ReflectionTestUtils.setField(metrics, "meterRegistry", registry);
        return metrics;
    }

    /**
     * 清理检查用 key。
     *
     * @param template Redis 模板
     */
    private static void cleanup(StringRedisTemplate template) {
        template.delete(LikeCacheKeys.state(TYPE, TARGET_ID, USER_ID));
        template.delete(LikeCacheKeys.count(TYPE, TARGET_ID));
        template.delete(LikeCacheKeys.countLease(TYPE, TARGET_ID));
    }

    /**
     * 兜底清理：异常路径下也不能留下测试 key。
     *
     * @param factory 连接工厂
     */
    private static void cleanup(LettuceConnectionFactory factory) {
        try {
            StringRedisTemplate template = new StringRedisTemplate(factory);
            template.afterPropertiesSet();
            cleanup(template);
        } catch (Exception ignored) {
            // 清理失败不掩盖原始断言异常；key 都有 TTL 兜底。
        }
    }

    private static void assertTrue(String name, boolean value) {
        if (value) {
            pass++;
            System.out.println("PASS " + name);
        } else {
            fail++;
            System.out.println("FAIL " + name);
        }
    }
}
