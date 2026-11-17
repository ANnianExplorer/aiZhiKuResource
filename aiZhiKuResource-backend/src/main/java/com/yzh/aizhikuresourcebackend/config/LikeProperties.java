package com.yzh.aizhikuresourcebackend.config;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeRateLimitAlgorithm;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 点赞模块配置。
 *
 * <p>缓存与限流都带独立开关：出问题时把对应 enabled 置 false，
 * 行为立即退回 Stage 1（直读 MySQL、无限流），不需要回滚代码或改表。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Data
@Component
@ConfigurationProperties(prefix = "like")
public class LikeProperties {

    /** 读路径缓存配置。 */
    private Cache cache = new Cache();

    /** 写命令限流配置。 */
    private RateLimit rateLimit = new RateLimit();

    /** Stage 3 实时计数配置。 */
    private Count count = new Count();

    /**
     * 缓存参数。
     */
    @Data
    public static class Cache {

        /** 总开关；false 时所有缓存读写直接返回空/空操作。 */
        private boolean enabled = true;

        /** 状态缓存基础 TTL（秒）。 */
        private int stateTtlSeconds = 300;

        /** 状态缓存随机抖动上限（秒），防止同批 key 同时过期。 */
        private int stateJitterSeconds = 60;

        /** 计数快照基础 TTL（秒）。 */
        private int countTtlSeconds = 30;

        /** 计数快照随机抖动上限（秒）。 */
        private int countJitterSeconds = 5;

        /** 回源租约时长（毫秒）。 */
        private long leaseMillis = 2000;
    }

    /**
     * 限流参数。
     */
    @Data
    public static class RateLimit {

        /** 总开关；false 时不做任何 Redis 限流调用。 */
        private boolean enabled = true;

        /**
         * 限流算法。
         *
         * <p>默认滑动窗口：任意连续 {@link #windowSeconds} 内不超过限制；
         * 设成 {@link LikeRateLimitAlgorithm#FIXED} 可退回 Stage 2 的固定窗口，
         * 用于对照或 Redis 兼容性回退。
         */
        private LikeRateLimitAlgorithm algorithm = LikeRateLimitAlgorithm.SLIDING;

        /** 单用户窗口内最大命令数。 */
        private int userLimit = 20;

        /** 单 IP 窗口内最大命令数。 */
        private int ipLimit = 100;

        /** 窗口长度（秒），两种算法共用。 */
        private int windowSeconds = 10;
    }

    /**
     * Stage 3 实时计数参数。
     *
     * <p>{@code enabled=false} 是整条链路的总回退开关：Redis 写策略退回事务内
     * MySQL 计数，读路径退回 Stage 2 快照。
     */
    @Data
    public static class Count {

        /** 实时计数总开关。 */
        private boolean enabled = true;

        /** 检查点 base 的基础 TTL（秒）。 */
        private int baseTtlSeconds = 60;

        /** base TTL 随机抖动上限（秒）。 */
        private int baseJitterSeconds = 15;

        /** base 回源租约时长（毫秒）。 */
        private long baseLeaseMillis = 2000;

        /** 排水任务开关；只影响检查点刷新，不影响 delta 实时读写。 */
        private boolean drainEnabled = true;

        /** 排水间隔（毫秒）。 */
        private long drainIntervalMs = 10_000;

        /** 排水首次延迟（毫秒），避开应用启动。 */
        private long drainInitialDelayMs = 15_000;

        /** 单轮 HSCAN 批量。 */
        private int drainBatchSize = 200;

        /** 单次任务最多处理的批次数，防止一轮跑太久。 */
        private int drainMaxBatches = 10;

        /** WAL 保留时长（小时）。 */
        private int walTtlHours = 24;

        /** 幂等批次表的保留天数。 */
        private int appliedBatchRetentionDays = 7;

        /** 对账任务开关。 */
        private boolean reconcileEnabled = true;

        /** 对账间隔（毫秒）。 */
        private long reconcileIntervalMs = 3_600_000;

        /** 对账首次延迟（毫秒）。 */
        private long reconcileInitialDelayMs = 300_000;
    }
}
