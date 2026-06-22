package com.yzh.aizhikuresourcebackend.manager.cache;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.json.JSONUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.PictureQueryRequest;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;

import java.util.concurrent.TimeUnit;

/**
 * 通用缓存管理
 * <p>
 * // todo 后续想改造成策略模式的方式，暂时先用这个通用管理类抽象一下缓存能力
 *
 * @author yzh
 * @since 2026/4/21
 **/
@Component
@Slf4j
public class CacheManager {
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    // 缓存对象操作类，提供 Redis 的字符串（String）类型的操作方法
    private ValueOperations<String, String> valueOperations;

    // 构造本地缓存，设置缓存容量和过期时间
    private final Cache<String, String> LOCAL_CACHE =
            Caffeine.newBuilder().initialCapacity(1024)
                    .maximumSize(10000L)
                    // 缓存 5 分钟移除
                    .expireAfterWrite(5L, TimeUnit.MINUTES)
                    .build();

    // 在构造函数执行时，@Resource 注入的 stringRedisTemplate 还未完成注入，导致 null 指针异常。
    // 解决方案： 将 ValueOperations 的初始化移到方法中，而不是在字段声明时初始化。
    @PostConstruct
    public void init() {
        this.valueOperations = stringRedisTemplate.opsForValue();
    }
    /**
     * redis 获取缓存
     */

    public String getPictureVOPageRedisCacheValue(Object object) {

        PictureQueryRequest pictureQueryRequest = (PictureQueryRequest) object;

        // 1. 构建缓存key
        String redisKey = getCacheKey(pictureQueryRequest);

        // 2. 构建缓存对象
        // 3. 尝试从 Redis 中获取缓存
        return valueOperations.get(redisKey);
    }
    public void setPictureVOPageRedisCacheValue(Object object, String cacheValue) {
        PictureQueryRequest pictureQueryRequest = (PictureQueryRequest) object;
        // 1. 构建缓存key
        String redisKey = getCacheKey(pictureQueryRequest);

        // 2. 构建缓存对象
        // 3. 将数据存入 Redis，并设置过期时间（例如 5 分钟）
        // 5-10分钟的随机缓存时间，目的是为了避免缓存雪崩（大量请求同时失效导致数据库压力过大）
        int expireTime = 300 + RandomUtil.randomInt(0, 300);
        valueOperations.set(redisKey, cacheValue, expireTime, TimeUnit.MINUTES);
    }

    /**
     * Caffeine 获取缓存
     */
    public String getPictureVOPageCaffeineCacheValue(Object object) {
        PictureQueryRequest pictureQueryRequest = (PictureQueryRequest) object;
        return LOCAL_CACHE.getIfPresent(getCacheKey(pictureQueryRequest));
    }
    /**
     * Caffeine 设置缓存
     */
    public void setPictureVOPageCaffeineCacheValue(Object object, String cacheValue) {
        PictureQueryRequest pictureQueryRequest = (PictureQueryRequest) object;
        LOCAL_CACHE.put(getCacheKey(pictureQueryRequest), cacheValue);
    }

    /**
     * 获取 cacheKey
     */
    private static String getCacheKey(PictureQueryRequest pictureQueryRequest) {
        String queryCondition = JSONUtil.toJsonStr(pictureQueryRequest);// 将查询条件转换为字符串
        String hashKey = DigestUtils.md5DigestAsHex(queryCondition.getBytes());// 对查询条件进行MD5加密，得到一个固定长度的字符串
        // 构建 cacheKey
        return "aiZhiKu:PictureVOPage:" + hashKey;
    }


}
