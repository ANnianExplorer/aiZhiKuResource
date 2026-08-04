package com.yzh.aizhikuresourcebackend.manager.cache;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 通用缓存门面（Facade Pattern）
 * <p>
 * 设计思想：
 * - 门面模式：对外提供统一的缓存 API，隐藏底层 Caffeine/Redis 的实现细节
 * - 策略模式：通过 CacheLevel 枚举选择不同的缓存策略，运行时动态切换
 * - 委托模式：所有操作委托给 CaffeineCacheManager 或 RedisCacheManager 执行
 * <p>
 * 缓存策略选择指南：
 * <pre>
 * ┌─────────────┬──────────────────────────────────────────────────────────┐
 * │   策略       │ 适用场景                                                │
 * ├─────────────┼──────────────────────────────────────────────────────────┤
 * │ LOCAL       │ 变化少、读频繁、单机够用（分类树、字典表、配置项）          │
 * │ DISTRIBUTED │ 需多机共享、数据量大（Session、用户 Token、分布式锁）       │
 * │ BOTH        │ 高频读 + 需多机一致（图片列表、热门资源、排行榜）           │
 * └─────────────┴──────────────────────────────────────────────────────────┘
 * </pre>
 * <p>
 * BOTH 策略的两级缓存原理：
 * <pre>
 *   请求 → L1(Caffeine) → 命中 → 返回（纳秒级，零网络开销）
 *                  ↓ 未命中
 *              L2(Redis) → 命中 → 写回 L1 → 返回（毫秒级）
 *                  ↓ 未命中
 *             Loader(DB) → 写入 L1 + L2 → 返回
 * </pre>
 * 优势：热数据走 L1 极速响应，冷数据回源 L2，L2 未命中才查 DB。
 * 效果：绝大多数请求命中 L1，DB 压力极低。
 * <p>
 * 使用示例：
 * <pre>
 *   // 1. 分类树：本地缓存，30 分钟过期（变化少，单机够用）
 *   commonCacheManager.get("categoryUserTree", "all", loader, LOCAL, 30);
 *
 *   // 2. 图片列表：两级缓存，5 分钟过期（高频读，需多机一致）
 *   commonCacheManager.get("pictureList", key, loader, BOTH, 5);
 *
 *   // 3. 用户 Session：仅 Redis，30 分钟过期（必须多机共享）
 *   commonCacheManager.get("session", userId, loader, DISTRIBUTED, 30);
 *
 *   // 4. 清除缓存（数据变更时）
 *   commonCacheManager.invalidate("categoryUserTree", "all", LOCAL);
 *   commonCacheManager.invalidateAll("pictureList", BOTH);
 * </pre>
 *
 * @author yzh
 * @since 2026/6/22
 * @see CaffeineCacheManager 本地缓存实现
 * @see RedisCacheManager Redis 分布式缓存实现
 */
@Component
@Slf4j
public class CommonCacheManager {

    /**
     * 本地缓存管理器（Caffeine）
     * <p>
     * 负责 LOCAL 策略的所有读写操作，以及 BOTH 策略的 L1 层。
     */
    @Resource
    private CaffeineCacheManager caffeineCacheManager;

    /**
     * Redis 分布式缓存管理器
     * <p>
     * 负责 DISTRIBUTED 策略的所有读写操作，以及 BOTH 策略的 L2 层。
     */
    @Resource
    private RedisCacheManager redisCacheManager;

    // ==================== 缓存空间常量 ====================
    // 新增缓存空间时，在此添加常量，命名规范：CACHE_ + 业务含义（大写下划线）

    /** 用户端分类树缓存空间 */
    public static final String CACHE_CATEGORY_USER_TREE = "categoryUserTree";

    // ==================== 缓存空间常量（新增互动/评论业务） ====================

    /** 评论点赞 delta 计数空间（key = commentId，value = 相对 DB 的增量） */
    public static final String CACHE_COMMENT_LIKE_DELTA = "comment:like:delta";

    /** 资源点赞总量快照空间（key = targetType:targetId，value = 总量） */
    public static final String CACHE_RESOURCE_LIKE_COUNT = "resource:like:count";

    /** 资源收藏总量快照空间 */
    public static final String CACHE_RESOURCE_FAVORITE_COUNT = "resource:favorite:count";

    // ==================== 标签模块缓存空间 ====================

    /** 热门标签（按 resourceCount 排序，BOTH 策略）*/
    public static final String CACHE_TAG_HOT = "tag:hot";

    /** 标签云数据（BOTH 策略）*/
    public static final String CACHE_TAG_CLOUD = "tag:cloud";

    /** 用户端标签列表（BOTH 策略，key = 查询条件 MD5）*/
    public static final String CACHE_TAG_LIST = "tag:list";

    /** 相关标签共现（LOCAL 策略，key = tagId）*/
    public static final String CACHE_TAG_RELATED = "tag:related";

    /** 标签联想（LOCAL 策略，key = prefix:limit）*/
    public static final String CACHE_TAG_SUGGEST = "tag:suggest";

    /**
     * 标签关联资源数 delta 计数（DISTRIBUTED only，key = tagId，value = 相对 DB 的增量）
     * <p>
     * 写入：每次建立/解除资源-标签关联时 INCR/DECR（TTL 72h）
     * 同步：定时任务 syncTagResourceCount 用 drainCounters 原子读取并清空，批量写 DB
     * <p>
     * 与评论点赞 delta（CACHE_COMMENT_LIKE_DELTA）完全相同的模式。
     */
    public static final String CACHE_TAG_COUNT_DELTA = "tag:count";

    /** 资源基本信息缓存空间（按 bizType+bizId 缓存 title/thumbnail，LOCAL 策略） */
    public static final String CACHE_RESOURCE_INFO = "resourceInfo";

    /** 评论敏感词 */
    public static final String CACHE_COMMENT_SENSITIVE_WORD = "comment:sensitiveWord";

    // ==================== 缓存策略枚举 ====================

    /**
     * 缓存策略枚举
     * <p>
     * 调用方根据业务场景选择合适的策略：
     * - LOCAL：纯本地，最快但不跨 JVM 同步
     * - DISTRIBUTED：纯 Redis，跨 JVM 同步但有网络开销
     * - BOTH：两级缓存，兼顾速度和一致性
     */
    public enum CacheLevel {
        /** 仅本地 Caffeine（最快，不跨 JVM 同步） */
        LOCAL,
        /** 仅 Redis 分布式（跨 JVM 同步，有网络开销） */
        DISTRIBUTED,
        /** L1 Caffeine + L2 Redis（本地优先，回源 Redis，写回本地） */
        BOTH
    }

    // ==================== 核心 API ====================

    /**
     * 获取缓存值（带自动加载）
     * <p>
     * 根据 CacheLevel 路由到不同的缓存实现：
     * - LOCAL → caffeineCacheManager.get()
     * - DISTRIBUTED → 内部 getDistributed()（处理 JSON 序列化）
     * - BOTH → 内部 getBoth()（处理两级查询和回写）
     *
     * @param cacheName     缓存空间名称（如 "categoryUserTree"）
     * @param key           缓存 key（如 "all" 或业务 ID）
     * @param loader        缓存未命中时的数据加载函数（通常是 DB 查询），返回 null 时不缓存
     * @param level         缓存策略（LOCAL / DISTRIBUTED / BOTH）
     * @param expireMinutes 过期时间（分钟）
     * @param <T>           缓存值类型（自动类型推断）
     * @return 缓存值，可能为 null（loader 返回 null 时）
     */
    public <T> T get(String cacheName, String key, Supplier<T> loader, CacheLevel level, long expireMinutes) {
        return get(cacheName, key, loader, level, expireMinutes, uncheckedObjectType());
    }

    /**
     * 获取缓存值（单对象，带自动加载 + 显式类型，类型安全）
     * <p>
     * ⚠️ 强烈建议 DISTRIBUTED / BOTH 策略始终使用本重载并传入准确的 {@code type}。
     * 原因：Redis 存的是 JSON 字符串，反序列化时会发生 <b>泛型擦除</b>——不传类型信息的话，
     * Hutool 只能把对象反序列化成 {@link cn.hutool.json.JSONObject}，而不是业务实体类。
     * <p>
     * <b>类型安全设计</b>：本方法用 {@code Class<T> type}（而不是 {@code Class<?>}）
     * 把方法的类型变量 {@code T} 与调用方传入的 {@code Class} 显式绑定——编译器会强制二者一致，
     * 调用方不可能出现"声明返回 Document，却传 Picture.class"这种编译期悄悄放过、运行期才炸的错误。
     * 反序列化内部用 {@code type.cast(...)} 做显式受检转换，异常在反序列化入口（离根因最近的地方）
     * 就会被发现并抛出，而不是漂到调用处的隐式 checkcast 才暴露。
     * <p>
     * LOCAL 策略不受影响（Caffeine 直接存对象引用，无序列化环节）。
     * <p>
     * 如果缓存的是 {@code List<X>}，请使用 {@link #getList} 而不是本方法——
     * 列表场景下 {@code T}（List&lt;X&gt;）和元素类型（X）本来就不是同一个类型，
     * 不能也不应该塞进同一个 {@code Class<T>} 参数里。
     *
     * @param cacheName     缓存空间名称
     * @param key           缓存 key
     * @param loader        缓存未命中时的数据加载函数
     * @param level         缓存策略
     * @param expireMinutes 过期时间（分钟）
     * @param type          缓存值的目标类型，与 {@code T} 强制一致
     * @param <T>           缓存值类型
     * @return 缓存值，可能为 null
     */
    public <T> T get(String cacheName, String key, Supplier<T> loader, CacheLevel level, long expireMinutes, Class<T> type) {
        return switch (level) {
            case LOCAL -> caffeineCacheManager.get(cacheName, key, loader, expireMinutes);
            case DISTRIBUTED -> getDistributed(cacheName, key, loader, expireMinutes, type);
            case BOTH -> getBoth(cacheName, key, loader, expireMinutes, type);
        };
    }

    /**
     * 获取缓存值（列表，带自动加载 + 显式元素类型，类型安全）
     * <p>
     * 专门用于 {@code List<T>} 场景（如标签列表、标签云）。{@code elementType} 是列表的
     * <b>元素类型</b>，与返回值 {@code List<T>} 的 {@code T} 强制一致——同样通过泛型绑定
     * 在编译期堵住"元素类型传错"的错误。
     *
     * @param cacheName     缓存空间名称
     * @param key           缓存 key
     * @param loader        缓存未命中时的数据加载函数（返回 List&lt;T&gt;）
     * @param level         缓存策略
     * @param expireMinutes 过期时间（分钟）
     * @param elementType   列表元素类型，与 {@code T} 强制一致
     * @param <T>           列表元素类型
     * @return 缓存的列表，可能为 null
     */
    public <T> List<T> getList(String cacheName, String key, Supplier<List<T>> loader, CacheLevel level, long expireMinutes, Class<T> elementType) {
        return switch (level) {
            case LOCAL -> caffeineCacheManager.get(cacheName, key, loader, expireMinutes);
            case DISTRIBUTED -> getDistributedList(cacheName, key, loader, expireMinutes, elementType);
            case BOTH -> getBothList(cacheName, key, loader, expireMinutes, elementType);
        };
    }

    /**
     * 无类型信息时的降级占位（仅供旧的 5 参数 {@code get()} 走 LOCAL 策略时使用）。
     * DISTRIBUTED / BOTH 策略下如果真的走到这里反序列化，会退化为 JSONObject，
     * 因此 5 参数旧签名已不建议在新代码中使用。
     */
    @SuppressWarnings("unchecked")
    private static <T> Class<T> uncheckedObjectType() {
        return (Class<T>) Object.class;
    }

    /**
     * 手动写入缓存
     * <p>
     * 适用于预热缓存或写入后主动更新缓存。
     * BOTH 策略会同时写入 L1 和 L2，保证两级数据一致。
     *
     * @param cacheName     缓存空间名称
     * @param key           缓存 key
     * @param value         缓存值（支持任意类型，内部自动序列化为 JSON）
     * @param level         缓存策略
     * @param expireMinutes 过期时间（分钟）
     */
    public void put(String cacheName, String key, Object value, CacheLevel level, long expireMinutes) {
        switch (level) {
            case LOCAL -> caffeineCacheManager.put(cacheName, key, value, expireMinutes);
            case DISTRIBUTED -> putDistributed(cacheName, key, value, expireMinutes);
            case BOTH -> {
                // 同时写入 L1 和 L2，保证两级数据一致
                caffeineCacheManager.put(cacheName, key, value, expireMinutes);
                putDistributed(cacheName, key, value, expireMinutes);
            }
        }
    }

    /**
     * 清除指定缓存
     * <p>
     * 典型场景：单条数据变更时，清除该条的缓存。
     * BOTH 策略会同时清除 L1 和 L2，避免脏数据。
     *
     * @param cacheName 缓存空间名称
     * @param key       要清除的缓存 key
     * @param level     缓存策略
     */
    public void invalidate(String cacheName, String key, CacheLevel level) {
        switch (level) {
            case LOCAL -> caffeineCacheManager.invalidate(cacheName, key);
            case DISTRIBUTED -> redisCacheManager.invalidate(cacheName, key);
            case BOTH -> {
                caffeineCacheManager.invalidate(cacheName, key);
                redisCacheManager.invalidate(cacheName, key);
            }
        }
    }

    /**
     * 清除整个缓存空间
     * <p>
     * 典型场景：批量数据变更后，清除整个缓存空间。
     * BOTH 策略会同时清除 L1 全部和 L2 按 pattern 匹配的所有 key。
     * <p>
     * ⚠️ 注意：此操作影响范围大，请确保只在数据确实变更时调用。
     *
     * @param cacheName 缓存空间名称
     * @param level     缓存策略
     */
    public void invalidateAll(String cacheName, CacheLevel level) {
        switch (level) {
            case LOCAL -> caffeineCacheManager.invalidateAll(cacheName);
            case DISTRIBUTED -> redisCacheManager.invalidateByPattern(cacheName);
            case BOTH -> {
                caffeineCacheManager.invalidateAll(cacheName);
                redisCacheManager.invalidateByPattern(cacheName);
            }
        }
    }

    // ==================== DISTRIBUTED 私有实现 ====================

    /**
     * Redis 分布式缓存读取
     * <p>
     * 执行流程：
     * 1. 从 Redis 读取 JSON 字符串
     * 2. 命中 → JSON 反序列化为对象 → 返回
     * 3. 未命中 → 调用 loader → JSON 序列化后写入 Redis → 返回
     * <p>
     * 注意：Redis 存储的是 JSON 字符串，这里用 Hutool 的 JSONUtil 做序列化/反序列化。
     * 如果遇到复杂类型（泛型嵌套等），可能需要自定义 TypeReference。
     *
     * @param cacheName     缓存空间名称
     * @param key           缓存 key
     * @param loader        数据加载函数
     * @param expireMinutes 过期时间（分钟）
     * @param <T>           缓存值类型
     * @return 缓存值
     */
    private <T> T getDistributed(String cacheName, String key, Supplier<T> loader, long expireMinutes, Class<T> type) {
        // 1. 从 Redis 读取
        String cached = redisCacheManager.get(cacheName, key);
        if (cached != null) {
            try {
                return deserializeRedisObject(cached, type);
            } catch (Exception e) {
                log.warn("Redis 缓存反序列化失败，清除脏数据 cacheName={} key={}", cacheName, key, e);
                redisCacheManager.invalidate(cacheName, key);
            }
        }
        // 2. 缓存未命中，调用 loader
        T loaded = loader.get();
        if (loaded != null) {
            // 对象 → JSON 字符串，写入 Redis
            redisCacheManager.put(cacheName, key, JSONUtil.toJsonStr(loaded), expireMinutes);
        }
        return loaded;
    }

    /**
     * Redis 分布式缓存读取（列表版），语义同 {@link #getDistributed}
     */
    private <T> List<T> getDistributedList(String cacheName, String key, Supplier<List<T>> loader, long expireMinutes, Class<T> elementType) {
        String cached = redisCacheManager.get(cacheName, key);
        if (cached != null) {
            try {
                return deserializeRedisList(cached, elementType);
            } catch (Exception e) {
                log.warn("Redis 缓存反序列化失败，清除脏数据 cacheName={} key={}", cacheName, key, e);
                redisCacheManager.invalidate(cacheName, key);
            }
        }
        List<T> loaded = loader.get();
        if (loaded != null) {
            redisCacheManager.put(cacheName, key, JSONUtil.toJsonStr(loaded), expireMinutes);
        }
        return loaded;
    }

    /**
     * Redis 分布式缓存写入
     * <p>
     * 将对象序列化为 JSON 字符串后写入 Redis。
     *
     * @param cacheName     缓存空间名称
     * @param key           缓存 key
     * @param value         缓存值（任意类型）
     * @param expireMinutes 过期时间（分钟）
     */
    private void putDistributed(String cacheName, String key, Object value, long expireMinutes) {
        redisCacheManager.put(cacheName, key, JSONUtil.toJsonStr(value), expireMinutes);
    }

    // ==================== BOTH 私有实现（L1 + L2 两级缓存） ====================

    /**
     * 两级缓存读取（L1 Caffeine + L2 Redis）
     * <p>
     * 执行流程：
     * <pre>
     *   1. 查 L1（Caffeine 本地缓存）
     *      ├─ 命中 → 直接返回（纳秒级，最快路径）
     *      └─ 未命中 ↓
     *
     *   2. 查 L2（Redis 分布式缓存）
     *      ├─ 命中 → JSON 反序列化 → 写回 L1 → 返回（毫秒级）
     *      └─ 未命中 ↓
     *
     *   3. 调用 loader（DB 查询）
     *      ├─ 返回非 null → 写入 L1 + L2 → 返回（秒级）
     *      └─ 返回 null → 不缓存，返回 null
     * </pre>
     * <p>
     * 优势分析：
     * - 热数据（频繁访问）：99% 命中 L1，响应时间 ~1μs
     * - 温数据（偶尔访问）：L1 未命中，回源 L2，响应时间 ~1ms
     * - 冷数据（首次访问）：L1 + L2 都未命中，查 DB，响应时间 ~10ms
     * - 效果：DB 只承受冷数据请求，热数据完全由缓存承载
     *
     * @param cacheName     缓存空间名称
     * @param key           缓存 key
     * @param loader        数据加载函数
     * @param expireMinutes 过期时间（分钟）
     * @param <T>           缓存值类型
     * @return 缓存值
     */
    private <T> T getBoth(String cacheName, String key, Supplier<T> loader, long expireMinutes, Class<T> type) {
        // 1. 查 L1（Caffeine）
        //    注意：这里传 () -> null 作为 loader，因为 L1 未命中时我们要继续查 L2
        //    而不是直接调用业务 loader
        T localValue = caffeineCacheManager.get(cacheName, key, () -> null, expireMinutes);
        if (localValue != null) {
            return localValue;
        }

        // 2. 查 L2（Redis）
        String redisValue = redisCacheManager.get(cacheName, key);
        if (redisValue != null) {
            try {
                // L2 命中，反序列化后写回 L1，下次访问直接走 L1
                T value = deserializeRedisObject(redisValue, type);
                caffeineCacheManager.put(cacheName, key, value, expireMinutes);
                return value;
            } catch (Exception e) {
                log.warn("Redis 缓存反序列化失败，清除脏数据 cacheName={} key={}", cacheName, key, e);
                redisCacheManager.invalidate(cacheName, key);
                caffeineCacheManager.invalidate(cacheName, key);
            }
        }

        // 3. L1 + L2 都未命中，调用 loader 从数据源加载
        T loaded = loader.get();
        if (loaded != null) {
            // 同时写入 L1 和 L2，保证两级数据一致
            caffeineCacheManager.put(cacheName, key, loaded, expireMinutes);
            redisCacheManager.put(cacheName, key, JSONUtil.toJsonStr(loaded), expireMinutes);
        }
        return loaded;
    }

    /**
     * 两级缓存读取（列表版），语义同 {@link #getBoth}
     */
    private <T> List<T> getBothList(String cacheName, String key, Supplier<List<T>> loader, long expireMinutes, Class<T> elementType) {
        List<T> localValue = caffeineCacheManager.get(cacheName, key, () -> null, expireMinutes);
        if (localValue != null) {
            return localValue;
        }

        String redisValue = redisCacheManager.get(cacheName, key);
        if (redisValue != null) {
            try {
                List<T> value = deserializeRedisList(redisValue, elementType);
                caffeineCacheManager.put(cacheName, key, value, expireMinutes);
                return value;
            } catch (Exception e) {
                log.warn("Redis 缓存反序列化失败，清除脏数据 cacheName={} key={}", cacheName, key, e);
                redisCacheManager.invalidate(cacheName, key);
                caffeineCacheManager.invalidate(cacheName, key);
            }
        }

        List<T> loaded = loader.get();
        if (loaded != null) {
            caffeineCacheManager.put(cacheName, key, loaded, expireMinutes);
            redisCacheManager.put(cacheName, key, JSONUtil.toJsonStr(loaded), expireMinutes);
        }
        return loaded;
    }


    /**
     * Redis JSON 反序列化：单对象场景，类型安全
     * <p>
     * {@code Class<T> type} 与方法自身的类型变量 {@code T} 强制绑定——编译器保证调用方
     * 不可能传入与 {@code T} 不一致的 {@code Class}。{@code type.cast(...)} 做显式受检转换，
     * 一旦 JSON 结构与 {@code type} 真的对不上，异常会在<b>本方法内部</b>就被发现并抛出
     * （异常定位距离根因最近），而不是漂到调用处的隐式 checkcast 才暴露。
     * <p>
     * {@code Object.class} 是唯一允许的例外——仅供旧的 5 参数 {@code get()} 走 LOCAL 之外的
     * 策略时兜底，此时会退化为返回 {@link cn.hutool.json.JSONObject}（不推荐，新代码不要依赖）。
     */
    private <T> T deserializeRedisObject(String redisValue, Class<T> type) {
        if (redisValue == null) {
            return null;
        }
        Object bean = JSONUtil.toBean(redisValue.trim(), type);
        return type.cast(bean);
    }

    /**
     * Redis JSON 反序列化：列表场景，类型安全
     * <p>
     * {@code Class<T> elementType} 与返回值 {@code List<T>} 的元素类型强制绑定，
     * {@link JSONArray#toList(Class)} 本身就是按 {@code Class<T>} 泛型返回 {@code List<T>}，
     * 不需要额外的强转。
     */
    private <T> List<T> deserializeRedisList(String redisValue, Class<T> elementType) {
        if (redisValue == null) {
            return null;
        }
        JSONArray array = JSONUtil.parseArray(redisValue.trim());
        return array.toList(elementType);
    }

    // ==================== 计数器 API 仅 DISTRIBUTED 有效 ====================

    /**
     * 原子自增计数器（计数器型 Redis 操作，仅 DISTRIBUTED 有效）
     *
     * @param cacheName 缓存空间名称
     * @param key       计数 key（如评论 ID 的字符串形式）
     * @param ttl       过期时间
     * @param unit      时间单位
     */
    public void increment(String cacheName, String key, long ttl, TimeUnit unit) {
        redisCacheManager.increment(cacheName, key, ttl, unit);
    }

    /**
     * 原子自减计数器
     */
    public void decrement(String cacheName, String key, long ttl, TimeUnit unit) {
        redisCacheManager.decrement(cacheName, key, ttl, unit);
    }

    /**
     * 获取单个计数器值
     *
     * @return 计数值，key 不存在时返回 null
     */
    public Integer getCounter(String cacheName, String key) {
        return redisCacheManager.getCounter(cacheName, key);
    }

    /**
     * 批量获取计数器（保序，用于 batchGetRedisLikeDeltas 等场景）
     *
     * @param cacheName 缓存空间名称
     * @param keys      key 列表（有序）
     * @return Map<key, 计数值>，不存在的 key 不包含在 map 中
     */
    public Map<String, Integer> batchGetCounters(String cacheName, List<String> keys) {
        return redisCacheManager.batchGetCounters(cacheName, keys);
    }

    /**
     * 写入计数器快照（用于 DB 同步后回写 Redis）
     */
    public void setCounter(String cacheName, String key, int value, long ttl, TimeUnit unit) {
        redisCacheManager.setCounter(cacheName, key, value, ttl, unit);
    }

    /**
     * 排水操作：扫描并原子清空指定缓存空间内所有计数器，返回业务 key → 计数值映射
     * <p>
     * 内部使用 SCAN 游标（非阻塞）+ Lua 脚本（MGET+DEL 原子）实现。
     * 调用方拿到 Map 后负责写 DB。
     *
     * @param cacheName 缓存空间名称（如 CACHE_COMMENT_LIKE_DELTA）
     * @return Map<业务key, 计数值>，空间为空时返回空 Map
     */
    public Map<String, Integer> drainCounters(String cacheName) {
        return redisCacheManager.drainCounters(cacheName);
    }


    /**
     * 带 WAL（写前日志）保护的 delta 排水
     * <p>
     * 相比 {@link #drainCounters}，多了一层"待应用快照"保护：
     * 排水后先把结果写入一个带 TTL 的快照 key，调用方写 DB 成功后再显式调用
     * {@link #ackDrainedCounters} 删除快照。如果写 DB 失败或进程崩溃，
     * 下次调用会先发现残留快照并重放，不会丢失这批 delta。
     *
     * @param cacheName 缓存空间名称
     * @return 本次排水得到的 delta（key=业务ID，value=增量）；如果发现有未确认的历史快照，会与本次结果合并
     */
    public Map<String, Integer> drainCountersWithWal(String cacheName) {
        return redisCacheManager.drainCountersWithWal(cacheName);
    }

    /**
     * 确认本批快照已成功写入 DB，删除 WAL
     */
    public void ackDrainedCounters(String cacheName) {
        redisCacheManager.ackDrainedCounters(cacheName);
    }
}
