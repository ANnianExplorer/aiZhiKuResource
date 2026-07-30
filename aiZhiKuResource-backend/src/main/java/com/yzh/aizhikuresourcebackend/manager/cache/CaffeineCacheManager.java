package com.yzh.aizhikuresourcebackend.manager.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Caffeine 本地缓存管理器
 * <p>
 * 基于 Caffeine（高性能 Java 缓存库）实现的本地缓存，特点：
 * - 纯内存访问，纳秒级响应，无网络开销
 * - 支持多缓存空间隔离，每个空间可独立配置过期时间和容量
 * - 懒加载：首次使用时才创建 Caffeine 实例
 * - 线程安全：底层 ConcurrentHashMap + Caffeine 自带并发支持
 * <p>
 * 适用场景：
 * - 变化频率低、读取频繁的数据（如分类树、字典表、配置项）
 * - 单机部署或不需要多机共享的场景
 * - 对一致性要求不高的场景（本地缓存无法跨 JVM 同步）
 * <p>
 * 不适用场景：
 * - 多机部署且要求强一致性 → 用 RedisCacheManager 或 BOTH 策略
 * - 数据量极大（百万级）→ 内存压力大，建议用 Redis
 * <p>
 * 核心设计：
 * - 用 {@code Map<String, Cache>} 管理多个缓存空间，避免所有数据混在一个 Cache 中
 * - {@code get()} 支持传入 Supplier，缓存未命中时自动加载并写入（Cache-Aside 模式）
 * - {@code computeIfAbsent} 保证同名缓存空间只创建一次（懒加载 + 幂等）
 * <p>
 * 使用示例：
 * <pre>
 *   // 1. 带自动加载的读取（推荐）
 *   //    缓存命中 → 直接返回
 *   //    缓存未命中 → 调用 loader 从 DB 加载 → 写入缓存 → 返回
 *   List&lt;CategoryUserVO&gt; tree = caffeineCacheManager.get(
 *       "categoryUserTree",      // 缓存空间名称
 *       "all",                   // 缓存 key
 *       () -&gt; categoryMapper.selectList(),  // 数据加载函数
 *       30                       // 过期时间（分钟）
 *   );
 *
 *   // 2. 手动写入缓存
 *   caffeineCacheManager.put("config", "siteName", "AI智库", 60);
 *
 *   // 3. 清除指定 key（如分类被修改时）
 *   caffeineCacheManager.invalidate("categoryUserTree", "all");
 *
 *   // 4. 清除整个缓存空间（如批量操作后）
 *   caffeineCacheManager.invalidateAll("categoryUserTree");
 * </pre>
 *
 * @author yzh
 * @since 2026/6/22
 * @see RedisCacheManager Redis 分布式缓存
 * @see CommonCacheManager 通用缓存门面
 */
@Component
@Slf4j
public class CaffeineCacheManager {

    /**
     * 缓存空间名称 → Caffeine Cache 实例
     * <p>
     * 用 ConcurrentHashMap 管理多个独立的缓存空间，
     * 不同业务（分类树、配置项等）使用不同的 cacheName，互不干扰。
     * <p>
     * key：缓存空间名称（如 "categoryUserTree"）
     * value：该空间对应的 Caffeine Cache 实例
     */
    private final Map<String, Cache<String, Object>> cacheMap = new ConcurrentHashMap<>();

    /**
     * 缓存配置常量 —— 各模块按需注册
     * <p>
     * 命名规范：CACHE_ + 业务含义（大写下划线）
     * 值规范：小驼峰，作为缓存空间的唯一标识
     */
    public static final String CACHE_CATEGORY_USER_TREE = "categoryUserTree";

    /**
     * 获取缓存值，缓存未命中时自动调用 loader 加载并写入缓存
     * <p>
     * 执行流程：
     * 1. 从缓存空间中查找 key
     * 2. 命中 → 直接返回（跳过 loader，零 DB 开销）
     * 3. 未命中 → 调用 loader.get() 从数据源加载
     * 4. loader 返回非 null → 写入缓存并返回
     * 5. loader 返回 null → 不缓存，直接返回 null
     *
     * @param cacheName     缓存空间名称（如 "categoryUserTree"）
     * @param key           缓存 key（如 "all" 或业务 ID）
     * @param loader        数据加载函数（通常是 DB 查询），返回 null 时不缓存
     * @param expireMinutes 过期时间（分钟），从写入开始计时
     * @param <T>           缓存值类型（自动类型推断）
     * @return 缓存值，可能为 null（loader 返回 null 时）
     */
    @SuppressWarnings("unchecked")
    public <T> T get(String cacheName, String key, Supplier<T> loader, long expireMinutes) {
        // 获取或创建该缓存空间的 Caffeine 实例
        Cache<String, Object> cache = getOrCreateCache(cacheName, expireMinutes);
        // 改用 Caffeine 原生的 `get(key, mappingFunction)` API，它内部对同一个 key 的并发加载天然做了单飞（基于 `ConcurrentHashMap.computeIfAbsent` 语义，
        // 同一 key 只有一个线程真正执行 loader，其余线程阻塞等待该结果直接返回，从根源上避免击穿
        Object value = cache.get(key, k -> loader.get());
        return (T) value;

        /**
         * `CaffeineCacheManager.get` 是手写的"查 → 未命中 → loader → 写"，不是 `LoadingCache`/`Caffeine.get(key, mappingFunction)`
         * 那种自带单飞（single-flight）能力的写法：热门标签、标签云这类读多、构建成本高的数据，一旦缓存过期，瞬时大量并发请求会同时执行 `loader.get()`，全部打到 DB（击穿）。
         */
//        // 尝试从缓存获取
//        Object value = cache.getIfPresent(key);
//        if (value != null) {
//            return (T) value;
//        }
//
//        // 缓存未命中，调用 loader 从数据源加载
//        T loaded = loader.get();
//        if (loaded != null) {
//            cache.put(key, loaded);
//            log.debug("缓存写入: cacheName={}, key={}", cacheName, key);
//        }
//        return loaded;
    }

    /**
     * 手动写入缓存
     * <p>
     * 适用于：
     * - 预热缓存（系统启动时加载热点数据）
     * - 写入后主动更新缓存（避免等待过期）
     *
     * @param cacheName     缓存空间名称
     * @param key           缓存 key
     * @param value         缓存值（支持任意类型，内部以 Object 存储）
     * @param expireMinutes 过期时间（分钟）
     */
    public void put(String cacheName, String key, Object value, long expireMinutes) {
        Cache<String, Object> cache = getOrCreateCache(cacheName, expireMinutes);
        cache.put(key, value);
    }

    /**
     * 清除指定缓存空间中的指定 key
     * <p>
     * 典型场景：单条数据变更时，只清除该条的缓存
     * 例如：修改了某个分类 → invalidate("categoryUserTree", "all")
     *
     * @param cacheName 缓存空间名称
     * @param key       要清除的缓存 key
     */
    public void invalidate(String cacheName, String key) {
        Cache<String, Object> cache = cacheMap.get(cacheName);
        if (cache != null) {
            cache.invalidate(key);
            log.debug("缓存清除: cacheName={}, key={}", cacheName, key);
        }
    }

    /**
     * 清除指定缓存空间中的所有 key
     * <p>
     * 典型场景：批量数据变更后，清除整个缓存空间
     * 例如：批量修改分类状态 → invalidateAll("categoryUserTree")
     * <p>
     * 注意：此操作会清除该空间下所有缓存，包括未过期的数据，
     * 请确保只在数据确实变更时调用，避免缓存命中率下降。
     *
     * @param cacheName 缓存空间名称
     */
    public void invalidateAll(String cacheName) {
        Cache<String, Object> cache = cacheMap.get(cacheName);
        if (cache != null) {
            cache.invalidateAll();
            log.debug("缓存空间全部清除: cacheName={}", cacheName);
        }
    }

    /**
     * 获取或创建缓存实例（懒加载，同名复用）
     * <p>
     * 使用 ConcurrentHashMap.computeIfAbsent 保证：
     * - 同名缓存空间只创建一次（幂等）
     * - 线程安全（ConcurrentHashMap 保证）
     * - 懒加载（首次调用时才创建 Caffeine 实例）
     *
     * @param cacheName     缓存空间名称
     * @param expireMinutes 过期时间（分钟），首次创建时确定，后续调用复用同一实例
     * @return Caffeine Cache 实例
     */
    private Cache<String, Object> getOrCreateCache(String cacheName, long expireMinutes) {

        // 在配置的过期时间基础上增加 ±15% 的随机扰动，打散批量写入数据的到期时间点，
        // 防止大量 key 同时失效导致瞬时全部回源 DB（缓存雪崩）
        long jitterMillis = ThreadLocalRandom.current().nextLong(
                -expireMinutes * 60_000L * 15 / 100,
                expireMinutes * 60_000L * 15 / 100 + 1
        );
        long actualExpireMillis = expireMinutes * 60_000L + jitterMillis;

        return cacheMap.computeIfAbsent(cacheName, name -> {
            log.info("创建本地缓存空间: name={}, expireMinutes={}", name, expireMinutes);
            return Caffeine.newBuilder()
                    // 初始容量：预估缓存条目数，避免频繁扩容
                    .initialCapacity(16)
                    // 最大条目数：超过此数量后，Caffeine 会按 W-TinyLFU 算法淘汰旧数据
                    .maximumSize(1000L)
                    // 写入后过期：从写入开始计时，超过指定时间后自动失效
                    // 注意：不是访问后刷新，适合变化频率低的数据
                    .expireAfterWrite(actualExpireMillis, TimeUnit.MILLISECONDS)
                    .build();
        });
    }
}
