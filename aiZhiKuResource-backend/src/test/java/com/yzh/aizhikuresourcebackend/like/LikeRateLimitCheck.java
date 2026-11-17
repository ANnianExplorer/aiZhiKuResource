package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheKeys;
import com.yzh.aizhikuresourcebackend.manager.like.SlidingWindowLikeRateLimitStrategy;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 真实 Redis 的滑动窗口限流检查（非 JUnit，避免 CI 无 Redis 时失败）。
 *
 * <p>验证三件事：单窗口顺序限流、并发原子性、窗口边界不会出现
 * 固定窗口的 2 倍突发。只使用测试专用 userId，结束后删除全部 key。
 *
 * @author yzh
 * @since 2026/11/17
 */
public class LikeRateLimitCheck {

    private static final long USER_ID = 999_999_919L;
    private static final int LIMIT = 20;
    private static final int WINDOW_SECONDS = 2;

    private static int pass;
    private static int fail;

    /**
     * 入口：连接本机 Redis 并跑 3 组边界断言。
     *
     * @param args 未使用
     */
    public static void main(String[] args) throws Exception {
        LettuceConnectionFactory factory = new LettuceConnectionFactory("127.0.0.1", 6379);
        factory.afterPropertiesSet();
        try {
            StringRedisTemplate template = new StringRedisTemplate(factory);
            template.afterPropertiesSet();
            SlidingWindowLikeRateLimitStrategy strategy = new SlidingWindowLikeRateLimitStrategy();
            ReflectionTestUtils.setField(strategy, "stringRedisTemplate", template);
            String key = LikeCacheKeys.rateUserSliding(USER_ID);

            // 场景 1：同一窗口内顺序请求，第 21 次必须被拒。
            int sequentialAllowed = 0;
            for (int i = 0; i < LIMIT + 1; i++) {
                if (strategy.tryAcquire(key, LIMIT, WINDOW_SECONDS, UUID.randomUUID().toString())) {
                    sequentialAllowed++;
                }
            }
            assertTrue("顺序 21 次只放行 20 次", sequentialAllowed == LIMIT);

            // 场景 2：清空后 21 线程同时抢，Lua 原子性保证恰好 20 放行。
            template.delete(key);
            int concurrentAllowed = runConcurrent(strategy, key, LIMIT + 1);
            assertTrue("并发 21 次恰好放行 20 次", concurrentAllowed == LIMIT);

            // 场景 3：边界不放大。t=0 放行 1 次，t≈1.8s 再放行 19 次占满窗口；
            // 跨过首个请求的 2s 窗口后只应释放 1 个名额，而不是整窗重置。
            template.delete(key);
            int primeAllowed = strategy.tryAcquire(key, LIMIT, WINDOW_SECONDS,
                    UUID.randomUUID().toString()) ? 1 : 0;
            assertTrue("边界准备：首个请求放行", primeAllowed == 1);
            Thread.sleep(1800);
            int fillAllowed = 0;
            for (int i = 0; i < LIMIT - 1; i++) {
                if (strategy.tryAcquire(key, LIMIT, WINDOW_SECONDS, UUID.randomUUID().toString())) {
                    fillAllowed++;
                }
            }
            assertTrue("边界准备：再放行 19 次占满窗口", fillAllowed == LIMIT - 1);
            Thread.sleep(500);
            int boundaryAllowed = 0;
            for (int i = 0; i < LIMIT; i++) {
                if (strategy.tryAcquire(key, LIMIT, WINDOW_SECONDS, UUID.randomUUID().toString())) {
                    boundaryAllowed++;
                }
            }
            assertTrue("跨过首个请求后只释放 1 个名额（无 2 倍突发）", boundaryAllowed == 1);

            cleanup(template, key);
            System.out.println("TOTAL_PASS=" + pass + " TOTAL_FAIL=" + fail);
            if (fail > 0) {
                System.exit(1);
            }
        } catch (Exception e) {
            System.out.println("FAIL unexpected=" + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        } finally {
            cleanup(factory, LikeCacheKeys.rateUserSliding(USER_ID));
            factory.destroy();
        }
    }

    /**
     * 并发抢窗口。
     *
     * <p>CountDownLatch 只负责让 21 个线程尽量同时发起，正确性由 Lua
     * 脚本的原子性保证，不依赖线程调度。
     *
     * @param strategy 滑动窗口策略
     * @param key      限流 key
     * @param threads  并发数
     * @return 放行数量
     * @throws Exception 线程池异常
     */
    private static int runConcurrent(SlidingWindowLikeRateLimitStrategy strategy,
                                     String key, int threads) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger allowed = new AtomicInteger();
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    if (strategy.tryAcquire(key, LIMIT, WINDOW_SECONDS,
                            UUID.randomUUID().toString())) {
                        allowed.incrementAndGet();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        return allowed.get();
    }

    /**
     * 清理检查用 key。
     *
     * @param template Redis 模板
     * @param key      限流 key
     */
    private static void cleanup(StringRedisTemplate template, String key) {
        template.delete(key);
    }

    /**
     * 兜底清理：异常路径下也不能留下测试 key。
     *
     * @param factory 连接工厂
     * @param key     限流 key
     */
    private static void cleanup(LettuceConnectionFactory factory, String key) {
        try {
            StringRedisTemplate template = new StringRedisTemplate(factory);
            template.afterPropertiesSet();
            cleanup(template, key);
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
