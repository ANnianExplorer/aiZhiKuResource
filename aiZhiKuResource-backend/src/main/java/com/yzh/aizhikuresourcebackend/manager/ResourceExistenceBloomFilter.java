package com.yzh.aizhikuresourcebackend.manager;

import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

/**
 * 资源存在性布隆过滤器
 * <p>
 * 用于防止查询"确实不存在"的资源 ID 时反复穿透缓存打到 DB。
 * <p>
 * 设计要点：
 * - 布隆过滤器只能回答"绝对不存在"或"可能存在"，不能用来替代真正的存在性判断，
 *   只作为"提前拦截"的第一道防线：命中"绝对不存在" → 直接返回 null，不再查缓存/DB；
 *   命中"可能存在" → 继续走原有的缓存 → DB 查询链路。
 * - 新增资源时必须同步 add 到布隆过滤器，否则会被误判为不存在（假阴性问题，
 *   布隆过滤器本身只有假阳性，没有假阴性，只要"新增时忘记 add"才会导致误判）。
 * - 每种资源类型独立一个过滤器，key 前缀区分（picture / document / video）。
 *
 * @author yzh
 * @since 2026/7/30
 */
@Component
@Slf4j
public class ResourceExistenceBloomFilter {

    @Resource
    private RedissonClient redissonClient;

    /** 预计元素数量：按当前资源规模的 10 倍预留，避免误判率随数据增长而上升 */
    private static final long EXPECTED_INSERTIONS = 1_000_000L;
    /** 误判率：0.1% 足够低，同时控制内存占用（越低占用内存越大） */
    private static final double FALSE_POSITIVE_RATE = 0.001;

    private static final String BLOOM_FILTER_KEY_PREFIX = "aiZhiKu:bloom:resource:";

    /**
     * 初始化布隆过滤器
     */
    @PostConstruct
    public void init() {
        for (String type : ResourceTypeEnum.getValues()) {
            // 创建布隆过滤器, 设置初始化参数
            RBloomFilter<Long> filter = redissonClient.getBloomFilter(BLOOM_FILTER_KEY_PREFIX + type);
            // tryInit 幂等：过滤器已存在则跳过，服务重启不会重新初始化清空数据
            filter.tryInit(EXPECTED_INSERTIONS, FALSE_POSITIVE_RATE);
        }
    }

    /**
     * 判断资源"是否绝对不存在"
     *
     * @return true 表示可以 100% 确定该 ID 不存在，调用方应直接短路返回，无需再查缓存/DB
     */
    public boolean definitelyNotExists(String targetType, Long resourceId) {
        RBloomFilter<Long> filter = redissonClient.getBloomFilter(BLOOM_FILTER_KEY_PREFIX + targetType);
        return !filter.contains(resourceId);
    }

    /**
     * 新增资源时调用，登记到布隆过滤器
     */
    public void register(String targetType, Long resourceId) {
        redissonClient.getBloomFilter(BLOOM_FILTER_KEY_PREFIX + targetType).add(resourceId);
    }


}