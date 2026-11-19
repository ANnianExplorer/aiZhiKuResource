package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheKeys;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCountStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.service.impl.LikeCountServiceImpl;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.mockito.Mockito;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 真实 Redis 的实时计数原语检查（非 JUnit，避免 CI 无 Redis 时失败）。
 *
 * <p>重点验证 Lua 的原子语义：归零删字段、取走 delta 时同步累加 base 并写 WAL、
 * base 缺失/脏值时不丢 delta、负增量与 TTL 行为。只使用测试专用 targetId，
 * 结束后删除全部 key。
 *
 * @author yzh
 * @since 2026/11/17
 */
public class LikeCountCheck {

    private static final String TYPE = "picture";
    private static final long TARGET_ID = 999_999_921L;
    private static final long OTHER_ID = 999_999_922L;

    private static int pass;
    private static int fail;

    private static final List<String> WAL_BATCHES = new ArrayList<>();

    /**
     * 入口：连接本机 Redis 并跑 Stage 3 计数语义断言。
     *
     * @param args 未使用
     */
    public static void main(String[] args) {
        LettuceConnectionFactory factory = new LettuceConnectionFactory("127.0.0.1", 6379);
        factory.afterPropertiesSet();
        try {
            StringRedisTemplate template = new StringRedisTemplate(factory);
            template.afterPropertiesSet();
            LikeCountStore store = countStoreOf(template);
            cleanup(template);

            checkDeltaZero(template, store);
            checkBaseAndTake(store);
            checkBaseMissing(store);
            checkNegativeDelta(store);
            checkInvalidBase(template, store);
            checkInvalidDelta(template, store);
            checkServiceReadsBasePlusDelta(store);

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
     * 增量累加与归零删字段。
     *
     * @param template Redis 模板
     * @param store    计数原语
     */
    private static void checkDeltaZero(StringRedisTemplate template, LikeCountStore store) {
        assertTrue("delta 首次累加 +3", store.addDelta(TYPE, TARGET_ID, 3));
        assertTrue("delta 读回 3", store.getDelta(TYPE, TARGET_ID).orElse(-1) == 3L);

        assertTrue("delta 反向累加 -3", store.addDelta(TYPE, TARGET_ID, -3));
        assertTrue("delta 归零后读不到", store.getDelta(TYPE, TARGET_ID).isEmpty());
        assertTrue("delta 归零后字段被 HDEL",
                !Boolean.TRUE.equals(template.opsForHash().hasKey(LikeCacheKeys.countDelta(),
                        LikeCacheKeys.countField(TYPE, TARGET_ID))));
    }

    /**
     * base 回填、原子取走、WAL 落盘、第二次取走为空。
     *
     * @param store 计数原语
     */
    private static void checkBaseAndTake(LikeCountStore store) {
        assertTrue("base SET NX 首次成功", store.putBaseIfAbsent(TYPE, TARGET_ID, 100L, 60));
        assertTrue("base SET NX 二次失败", !store.putBaseIfAbsent(TYPE, TARGET_ID, 200L, 60));
        assertTrue("base 读回 100", store.getBase(TYPE, TARGET_ID).orElse(-1) == 100L);

        store.addDelta(TYPE, TARGET_ID, 5);
        String batch = batchId();
        LikeCountStore.TakeResult first = store.takeDelta(TYPE, TARGET_ID, batch, 1);
        assertTrue("取走 delta 返回 TAKEN", first.status() == LikeCountStore.TakeStatus.TAKEN
                && first.value() == 5L);
        assertTrue("取走后 delta 字段消失", store.getDelta(TYPE, TARGET_ID).isEmpty());
        assertTrue("取走后 base 原子累加到 105", store.getBase(TYPE, TARGET_ID)
                .orElse(-1) == 105L);

        Map<String, Long> wal = store.readWal(batch);
        assertTrue("WAL 记录本批 delta",
                wal.getOrDefault(LikeCacheKeys.countField(TYPE, TARGET_ID), 0L) == 5L);

        LikeCountStore.TakeResult second = store.takeDelta(TYPE, TARGET_ID, batch, 1);
        assertTrue("同一字段第二次取走返回 NO_DELTA",
                second.status() == LikeCountStore.TakeStatus.NO_DELTA);
    }

    /**
     * base 缺失时不得取走 delta。
     *
     * @param store 计数原语
     */
    private static void checkBaseMissing(LikeCountStore store) {
        store.addDelta(TYPE, OTHER_ID, 2);
        LikeCountStore.TakeResult missing = store.takeDelta(TYPE, OTHER_ID, batchId(), 1);
        assertTrue("base 缺失返回 BASE_MISSING",
                missing.status() == LikeCountStore.TakeStatus.BASE_MISSING);
        assertTrue("base 缺失时 delta 保留", store.getDelta(TYPE, OTHER_ID)
                .orElse(-1) == 2L);

        store.putBaseIfAbsent(TYPE, OTHER_ID, 10L, 60);
        LikeCountStore.TakeResult retry = store.takeDelta(TYPE, OTHER_ID, batchId(), 1);
        assertTrue("补建 base 后可取走", retry.status() == LikeCountStore.TakeStatus.TAKEN);
        assertTrue("补建 base 累加正确", store.getBase(TYPE, OTHER_ID).orElse(-1) == 12L);
    }

    /**
     * 负增量必须能正常取走并递减 base。
     *
     * @param store 计数原语
     */
    private static void checkNegativeDelta(LikeCountStore store) {
        store.addDelta(TYPE, TARGET_ID, -6);
        LikeCountStore.TakeResult result = store.takeDelta(TYPE, TARGET_ID, batchId(), 1);
        assertTrue("负增量返回 TAKEN 且值为 -6", result.status() == LikeCountStore.TakeStatus.TAKEN
                && result.value() == -6L);
        assertTrue("base 递减到 99", store.getBase(TYPE, TARGET_ID).orElse(-1) == 99L);
    }

    /**
     * base 脏值：返回 INVALID_BASE，delta 不丢。
     *
     * @param template Redis 模板
     * @param store    计数原语
     */
    private static void checkInvalidBase(StringRedisTemplate template, LikeCountStore store) {
        template.opsForValue().set(LikeCacheKeys.countBase(TYPE, TARGET_ID), "not-a-number");
        store.addDelta(TYPE, TARGET_ID, 1);

        LikeCountStore.TakeResult result = store.takeDelta(TYPE, TARGET_ID, batchId(), 1);
        assertTrue("base 脏值返回 INVALID_BASE",
                result.status() == LikeCountStore.TakeStatus.INVALID_BASE);
        assertTrue("base 脏值时 delta 保留", store.getDelta(TYPE, TARGET_ID)
                .orElse(-1) == 1L);

        store.deleteBase(TYPE, TARGET_ID);
        store.putBaseIfAbsent(TYPE, TARGET_ID, 50L, 60);
        LikeCountStore.TakeResult retry = store.takeDelta(TYPE, TARGET_ID, batchId(), 1);
        assertTrue("重建 base 后可取走保留的 delta",
                retry.status() == LikeCountStore.TakeStatus.TAKEN);
    }

    /**
     * delta 脏值：返回 INVALID_DELTA，字段保留由调用方清理。
     *
     * @param template Redis 模板
     * @param store    计数原语
     */
    private static void checkInvalidDelta(StringRedisTemplate template, LikeCountStore store) {
        template.opsForHash().put(LikeCacheKeys.countDelta(),
                LikeCacheKeys.countField(TYPE, TARGET_ID), "abc");

        LikeCountStore.TakeResult result = store.takeDelta(TYPE, TARGET_ID, batchId(), 1);
        assertTrue("delta 脏值返回 INVALID_DELTA",
                result.status() == LikeCountStore.TakeStatus.INVALID_DELTA);
        store.deleteDeltaField(LikeCacheKeys.countField(TYPE, TARGET_ID));
        assertTrue("清理后 delta 字段消失",
                store.getDelta(TYPE, TARGET_ID).isEmpty());
    }

    /**
     * 服务层读：base + delta，且 base 命中时不需要回源 DB。
     *
     * @param store 计数原语
     */
    private static void checkServiceReadsBasePlusDelta(LikeCountStore store) {
        // 前面的用例可能留下 base 51，先删掉保证这里读到的是 200。
        store.deleteBase(TYPE, TARGET_ID);
        store.putBaseIfAbsent(TYPE, TARGET_ID, 200L, 60);
        store.addDelta(TYPE, TARGET_ID, 7);

        LikeProperties properties = new LikeProperties();
        properties.getCount().setEnabled(true);
        LikeCountServiceImpl service = new LikeCountServiceImpl();
        ReflectionTestUtils.setField(service, "countStore", store);
        ReflectionTestUtils.setField(service, "properties", properties);
        ReflectionTestUtils.setField(service, "likeStore", Mockito.mock(LikeStore.class));
        ReflectionTestUtils.setField(service, "metrics", metricsOf(new SimpleMeterRegistry()));

        assertTrue("服务层 getCount = base 200 + delta 7", service.getCount(TYPE, TARGET_ID) == 207L);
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
     * 构造计数原语。
     *
     * @param template Redis 模板
     * @return 计数原语
     */
    private static LikeCountStore countStoreOf(StringRedisTemplate template) {
        LikeCountStore store = new LikeCountStore();
        ReflectionTestUtils.setField(store, "stringRedisTemplate", template);
        ReflectionTestUtils.setField(store, "metrics", metricsOf(new SimpleMeterRegistry()));
        return store;
    }

    private static String batchId() {
        String batchId = "check-" + System.nanoTime();
        WAL_BATCHES.add(batchId);
        return batchId;
    }

    /**
     * 清理检查用 key。
     *
     * @param template Redis 模板
     */
    private static void cleanup(StringRedisTemplate template) {
        try {
            template.opsForHash().delete(LikeCacheKeys.countDelta(),
                    LikeCacheKeys.countField(TYPE, TARGET_ID),
                    LikeCacheKeys.countField(TYPE, OTHER_ID));
            template.delete(LikeCacheKeys.countBase(TYPE, TARGET_ID));
            template.delete(LikeCacheKeys.countBase(TYPE, OTHER_ID));
            template.delete(LikeCacheKeys.countBaseLease(TYPE, TARGET_ID));
            template.delete(LikeCacheKeys.countBaseLease(TYPE, OTHER_ID));
            for (String batch : WAL_BATCHES) {
                template.delete(LikeCacheKeys.countWal(batch));
            }
            WAL_BATCHES.clear();
        } catch (Exception ignored) {
            // 清理失败不掩盖原始断言异常；base/WAL 都有 TTL 兜底。
        }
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
            // 清理失败不掩盖原始断言异常。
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
