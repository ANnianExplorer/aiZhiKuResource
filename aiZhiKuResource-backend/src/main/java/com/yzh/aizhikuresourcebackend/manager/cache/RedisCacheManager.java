package com.yzh.aizhikuresourcebackend.manager.cache;

import cn.hutool.core.util.RandomUtil;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Redis 分布式缓存管理器
 * <p>
 * 基于 Spring Data Redis 实现的分布式缓存，特点：
 * - 跨 JVM 共享：多机部署时数据一致，适合集群环境
 * - 持久化：Redis 支持 RDB/AOF 持久化，重启不丢数据
 * - 丰富的数据结构：当前使用 String 类型，后续可扩展 Hash/List 等
 * <p>
 * 适用场景：
 * - 多机部署且要求数据共享（如 Session、用户 Token）
 * - 数据量大，不适合放本地内存（如图片列表缓存）
 * - 需要分布式锁、发布订阅等高级特性
 * <p>
 * 不适用场景：
 * - 对延迟极其敏感（网络往返 ~1ms vs 本地 ~1ns）
 * - Redis 不可用时的降级场景（需配合熔断）
 * <p>
 * 缓存雪崩防护：
 * - 所有缓存过期时间加入随机偏移（0~300 秒），避免大量 key 同时失效
 * - 偏移范围可通过 RANDOM_OFFSET_MAX_SECONDS 调整
 * <p>
 * Key 命名规范：
 * - 格式：aiZhiKu:{cacheName}:{key}
 * - 示例：aiZhiKu:categoryUserTree:all
 * - 前缀 "aiZhiKu:" 避免与其他业务 Redis key 冲突
 * <p>
 * 使用示例：
 * <pre>
 *   // 1. 写入缓存（JSON 字符串），10 分钟过期
 *   //    实际过期时间 = 10*60 + random(0,300) 秒，防止雪崩
 *   redisCacheManager.put("pictureList", "page:1", jsonString, 10);
 *
 *   // 2. 读取缓存
 *   String value = redisCacheManager.get("pictureList", "page:1");
 *   if (value != null) {
 *       PictureListVO vo = JSONUtil.toBean(value, PictureListVO.class);
 *   }
 *
 *   // 3. 清除指定 key（单条数据变更时）
 *   redisCacheManager.invalidate("pictureList", "page:1");
 *
 *   // 4. 按缓存空间批量清除（批量操作后）
 *   //    注意：内部使用 KEYS 命令，生产环境数据量大时建议用 SCAN
 *   redisCacheManager.invalidateByPattern("pictureList");
 * </pre>
 *
 * @author yzh
 * @see CaffeineCacheManager 本地缓存
 * @see CommonCacheManager 通用缓存门面
 * @since 2026/6/22
 */
@Component
@Slf4j
public class RedisCacheManager {

    /**
     * 缓存 key 前缀
     * <p>
     * 所有缓存 key 统一加前缀，避免与项目中其他 Redis key 冲突。
     * 命名规范：项目名:业务模块:具体key
     */
    private static final String KEY_PREFIX = "aiZhiKu:";
    /**
     * 是否启用随机过期偏移（防止缓存雪崩）
     * <p>
     * 缓存雪崩：大量 key 在同一时间集中失效，导致请求瞬间涌入数据库。
     * 解决方案：在基础过期时间上加随机偏移，使过期时间分散。
     * <p>
     * 例：expireMinutes=10，偏移范围 0~300 秒
     * 实际过期时间 = 600 + random(0, 300) = 600~900 秒
     */
    private static final boolean RANDOM_EXPIRE_OFFSET = true;
    /**
     * 随机偏移范围（秒）
     * <p>
     * 默认 0~300 秒（0~5 分钟），根据业务场景调整：
     * - 高并发场景：增大偏移范围，更分散
     * - 低并发场景：减小偏移范围，过期更均匀
     */
    private static final int RANDOM_OFFSET_MAX_SECONDS = 300;
    /**
     * Spring Redis 模板类，封装了 Redis 的基本操作
     * <p>
     * StringRedisTemplate vs RedisTemplate：
     * - StringRedisTemplate：key 和 value 都是 String，序列化简单
     * - RedisTemplate：支持自定义序列化器（JSON/JDK 等）
     * - 这里选择 StringRedisTemplate，因为缓存值由调用方自行序列化为 JSON
     */
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    /**
     * Redis String 类型操作对象
     * <p>
     * 提供 set/get/incr 等基本操作，通过 @PostConstruct 初始化，
     * 避免构造函数注入时 Redis 连接未就绪的问题。
     */
    private ValueOperations<String, String> valueOperations;

    /**
     * 初始化 ValueOperations
     * <p>
     * 使用 @PostConstruct 而非构造函数注入，因为：
     * - @Resource 注入的 StringRedisTemplate 在构造函数执行时可能还未完成注入
     * - @PostConstruct 在依赖注入完成后执行，保证 Redis 连接可用
     */
    @PostConstruct
    public void init() {
        this.valueOperations = stringRedisTemplate.opsForValue();
    }

    /**
     * 获取缓存值
     * <p>
     * 执行流程：
     * 1. 构建完整 Redis key（前缀 + 空间名 + key）
     * 2. 调用 Redis GET 命令获取值
     * 3. 返回 JSON 字符串，不存在时返回 null
     * <p>
     * 注意：返回的是 JSON 字符串，调用方需要自行反序列化。
     * 这样设计是因为不同缓存空间的值类型不同，统一用 JSON 更灵活。
     *
     * @param cacheName 缓存空间名称（如 "pictureList"）
     * @param key       缓存 key（如 "page:1" 或业务 ID）
     * @return 缓存的 JSON 字符串，不存在时返回 null
     */
    public String get(String cacheName, String key) {
        String redisKey = buildKey(cacheName, key);
        return valueOperations.get(redisKey);
    }

    /**
     * 写入缓存
     * <p>
     * 执行流程：
     * 1. 构建完整 Redis key
     * 2. 计算实际过期时间（基础时间 + 随机偏移）
     * 3. 调用 Redis SET 命令写入，同时设置过期时间
     * <p>
     * 过期时间计算示例：
     * - expireMinutes = 5
     * - 基础时间 = 5 * 60 = 300 秒
     * - 随机偏移 = random(0, 300) = 127 秒
     * - 实际过期时间 = 300 + 127 = 427 秒 ≈ 7 分钟
     *
     * @param cacheName     缓存空间名称
     * @param key           缓存 key
     * @param value         缓存值（JSON 字符串，由调用方序列化）
     * @param expireMinutes 基础过期时间（分钟），实际会加上随机偏移
     */
    public void put(String cacheName, String key, String value, long expireMinutes) {
        String redisKey = buildKey(cacheName, key);
        long expireSeconds = expireMinutes * 60;

        // 随机偏移，防止缓存雪崩
        // 原理：让不同 key 的过期时间分散开，避免同时失效冲击数据库
        if (RANDOM_EXPIRE_OFFSET) {
            expireSeconds += RandomUtil.randomInt(0, RANDOM_OFFSET_MAX_SECONDS);
        }

        valueOperations.set(redisKey, value, expireSeconds, TimeUnit.SECONDS);
        log.debug("Redis 缓存写入: key={}, expire={}s", redisKey, expireSeconds);
    }

    /**
     * 清除指定缓存
     * <p>
     * 典型场景：单条数据变更时，只清除该条的缓存
     * 例：修改了图片 → redisCacheManager.invalidate("pictureList", "page:1")
     *
     * @param cacheName 缓存空间名称
     * @param key       要清除的缓存 key
     */
    public void invalidate(String cacheName, String key) {
        String redisKey = buildKey(cacheName, key);
        stringRedisTemplate.delete(redisKey);
        log.debug("Redis 缓存清除: key={}", redisKey);
    }

    /**
     * 按缓存空间批量清除（通过 pattern 匹配）
     * <p>
     * 典型场景：批量数据变更后，清除整个缓存空间
     * 例：批量修改分类 → redisCacheManager.invalidateByPattern("categoryUserTree")
     * <p>
     * 实现原理：
     * - 使用 Redis KEYS 命令匹配所有符合条件的 key
     * - 然后批量 DELETE
     * <p>
     * ⚠️ 性能警告：
     * - KEYS 命令会遍历所有 key，O(N) 复杂度
     * - 生产环境 key 数量大时（>10 万）可能阻塞 Redis
     * - 建议：数据量大时改用 SCAN 命令或维护 key 集合
     *
     * @param cacheName 缓存空间名称
     */
    public void invalidateByPattern(String cacheName) {
        String pattern = buildKey(cacheName, "*");
        var keys = stringRedisTemplate.keys(pattern);
        if (keys != null && !keys.isEmpty()) {
            stringRedisTemplate.delete(keys);
            log.debug("Redis 缓存批量清除: pattern={}, count={}", pattern, keys.size());
        }
    }

    /**
     * 构建 Redis key
     * <p>
     * 格式：aiZhiKu:{cacheName}:{key}
     * 示例：aiZhiKu:categoryUserTree:all
     *
     * @param cacheName 缓存空间名称
     * @param key       缓存 key
     * @return 完整的 Redis key
     */
    private String buildKey(String cacheName, String key) {
        return KEY_PREFIX + cacheName + ":" + key;
    }

    // ==================== 计数器操作（用于点赞 delta、互动计数） ====================

    /**
     * 原子自增，同时刷新 TTL
     * <p>
     * 使用场景：点赞 +1，每次操作都刷新过期时间，防止热门评论 key 过期丢失 delta
     *
     * @param cacheName 缓存空间名称
     * @param key       缓存 key（如评论 ID）
     * @param ttl       过期时间
     * @param unit      时间单位
     */
    public void increment(String cacheName, String key, long ttl, TimeUnit unit) {
        String redisKey = buildKey(cacheName, key);
        stringRedisTemplate.opsForValue().increment(redisKey);
        stringRedisTemplate.expire(redisKey, ttl, unit);
    }

    /**
     * 原子自减，同时刷新 TTL
     */
    public void decrement(String cacheName, String key, long ttl, TimeUnit unit) {
        String redisKey = buildKey(cacheName, key);
        stringRedisTemplate.opsForValue().decrement(redisKey);
        stringRedisTemplate.expire(redisKey, ttl, unit);
    }

    /**
     * 获取 单个 计数器值
     */
    public Integer getCounter(String cacheName, String key) {
        String redisKey = buildKey(cacheName, key);
        String val = valueOperations.get(redisKey);
        return val == null ? null : Integer.parseInt(val);
    }
    /**
     * 批量获取计数器（保序）
     * <p>
     * 使用场景：批量读取评论点赞 delta，一次 MGET 替代 N 次 GET
     * 关键：参数用 List 而非 Set，保证 keys 与返回 values 的下标一一对应
     *
     * @param cacheName 缓存空间名称
     * @param keys      key 列表（有序，与返回值下标对应）
     * @return Map<key, 计数值>，key 不存在时不出现在 map 中
     */
    public Map<String, Integer> batchGetCounters(String cacheName, List<String> keys) {
        if (keys == null || keys.isEmpty()) return Collections.emptyMap();
        // 遍历得到 redisKeys
        List<String> redisKeys = keys.stream()
                .map(key -> buildKey(cacheName, key))
                .toList();
        List<String> values = stringRedisTemplate.opsForValue().multiGet(redisKeys);
        HashMap<String, Integer> hashMap = new HashMap<>();
        if (values != null) {
            for (int i = 0; i < keys.size(); i++) {
                String val = values.get(i);
                if (val != null) {
                    hashMap.put(keys.get(i), Integer.parseInt(val));
                }
            }
        }
        return hashMap;
    }

    /**
     * 设置计数器值（用于从 DB 同步回 Redis 的快照写入）
     */
    public void setCounter(String cacheName, String key, int value, long ttl, TimeUnit unit) {
        String redisKey = buildKey(cacheName, key);
        long expireSeconds = unit.toSeconds(ttl);

        // 复用 put() 的随机偏移逻辑，防止批量写入后 key 同时失效引发雪崩
        if (RANDOM_EXPIRE_OFFSET) {
            expireSeconds += RandomUtil.randomInt(0, RANDOM_OFFSET_MAX_SECONDS);
        }

        valueOperations.set(redisKey, String.valueOf(value), expireSeconds, TimeUnit.SECONDS);
    }
    /**
     * 排水操作：扫描缓存空间内所有 key，原子读取计数值后批量删除
     * <p>
     * 专为定时同步任务设计（如 syncCommentLikeCountToDB）：
     * 1. SCAN 游标分批扫描该空间下全部 key（非阻塞，替代 O(N) 阻塞的 KEYS 命令）
     * 2. Lua 脚本原子执行 MGET + DEL：两步合并为单个 Redis 命令，
     *    消除 "MGET 之后、DEL 之前 新 INCR 写入被误删" 的时间窗口竞态
     * 3. 返回 Map<业务key, 计数值>，供调用方写 DB
     * <p>
     * 该方法仅适合在定时任务（低频调用）中使用，不可在请求链路中调用。
     *
     * @param cacheName 缓存空间名称
     * @return Map<业务key（不含前缀）, 计数值>，若空间内无 key 返回空 Map
     */
    public Map<String, Integer> drainCounters(String cacheName) {
        String pattern = buildKey(cacheName, "*");

        // Step 1: SCAN 游标收集所有 key（非阻塞，count=200 控制每批扫描量）
        List<String> keyList = new ArrayList<>();
        ScanOptions options = ScanOptions.scanOptions().match(pattern).count(200).build();
        try (Cursor<String> cursor = stringRedisTemplate.scan(options)) {
            cursor.forEachRemaining(keyList::add);
        }
        if (keyList.isEmpty()) return Collections.emptyMap();

        // Step 2: Lua 脚本原子执行 MGET + DEL
        //   Redis 保证同一 Lua 脚本内所有命令原子执行，
        //   MGET 读到值后 DEL 立即删除，不存在中间窗口
        DefaultRedisScript<List<Object>> script = getListDefaultRedisScript();

        // execute 对 List 返回类型不会返回 null（Lua 空表 → 空 List），直接使用
        List<Object> values = stringRedisTemplate.execute(script, keyList);

        // Step 3: 组装结果，去除 Redis key 前缀还原业务 key
        Map<String, Integer> result = new HashMap<>();
        String prefix = buildKey(cacheName, ""); // "aiZhiKu:{cacheName}:"
        for (int i = 0; i < keyList.size(); i++) {
            Object val = values.get(i);
            if (val == null) continue;
            try {
                String businessKey = keyList.get(i).substring(prefix.length());
                result.put(businessKey, Integer.parseInt(val.toString()));
            } catch (NumberFormatException e) {
                log.error("drainCounters 解析失败: key={}", keyList.get(i));
            }
        }

        log.info("drainCounters: 空间={}, 排水 {} 个 key", cacheName, result.size());
        return result;
    }

    /**
     * 获取 Lua 脚本
     */
    @NotNull
    private static DefaultRedisScript<List<Object>> getListDefaultRedisScript() {
        String luaScript = "local vals = redis.call('MGET', unpack(KEYS)) " +
                        "redis.call('DEL', unpack(KEYS)) " +
                        "return vals";

        // DefaultRedisScript 指定泛型，避免原始类型警告；Class 强转为具体泛型类型
        DefaultRedisScript<List<Object>> script = new DefaultRedisScript<>();
        script.setScriptText(luaScript);
        @SuppressWarnings("unchecked")
        Class<List<Object>> listType = (Class<List<Object>>) (Class<?>) List.class;
        script.setResultType(listType);
        return script;
    }

    // RedisCacheManager.java —— 新增方法  参考 10-并发与缓存一致性技术升级方案.md
    // ============================================================================
//    // Step 1：原子排水——Redis 中的 delta 已经被删除
//    Map<String, Integer> deltas = commonCacheManager.drainCounters(CommonCacheManager.CACHE_TAG_COUNT_DELTA);
//    // ...
//    // Step 3：批量写 DB —— 如果这一步失败（网络抖动、DB 主从切换、进程被 kill），
//    // Redis 里的 delta 已经没了，这批增量将永久丢失，且没有任何补偿手段
//    this.update(new LambdaUpdateWrapper<Tag>().setSql(sql).in(Tag::getId, tagIds));

    // ============================================================================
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
        String walKey = "aiZhiKu:wal:" + cacheName;

        // 1. 先检查是否有上一轮未确认的快照（说明上次写 DB 失败或进程崩溃）
        Map<Object, Object> pending = stringRedisTemplate.opsForHash().entries(walKey);
        Map<String, Integer> merged = new HashMap<>();
        if (!pending.isEmpty()) {
            log.warn("drainCountersWithWal[{}]: 发现 {} 条未确认的历史快照，将合并重放", cacheName, pending.size());
            pending.forEach((k, v) -> merged.put((String) k, Integer.parseInt((String) v)));
        }

        // 2. 正常排水本次新增的 delta
        Map<String, Integer> fresh = drainCounters(cacheName);
        fresh.forEach((k, v) -> merged.merge(k, v, Integer::sum));

        if (merged.isEmpty()) {
            return merged;
        }

        // 3. 写入快照（WAL），TTL 1 小时兜底防止 ack 逻辑本身有 bug 导致快照永久残留
        Map<String, String> walEntries = new HashMap<>();
        merged.forEach((k, v) -> walEntries.put(k, String.valueOf(v)));
        stringRedisTemplate.opsForHash().putAll(walKey, walEntries);
        stringRedisTemplate.expire(walKey, Duration.ofHours(1));

        return merged;
    }

    /**
     * 确认本批快照已成功写入 DB，删除 WAL
     */
    public void ackDrainedCounters(String cacheName) {
        stringRedisTemplate.delete("aiZhiKu:wal:" + cacheName);
    }
}
