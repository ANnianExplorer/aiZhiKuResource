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

    /** 对照入口开关，仅在 loadtest 环境生效。 */
    private boolean comparisonEndpointsEnabled;

    /** 读路径缓存配置。 */
    private Cache cache = new Cache();

    /** 写命令限流配置。 */
    private RateLimit rateLimit = new RateLimit();

    /** Stage 3 实时计数配置。 */
    private Count count = new Count();

    /** Stage 4 RocketMQ 异步写入配置。 */
    private Mq mq = new Mq();

    /** 回执保留与清理配置。 */
    private Receipt receipt = new Receipt();

    /**
     * 缓存参数。
     */
    @Data
    public static class Cache {

        /** 总开关；false 时所有缓存读写直接返回空/空操作。 */
        private boolean enabled;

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

        /**
         * 可信代理的 remoteAddr 正则；命中时才读取 X-Forwarded-For。
         *
         * <p>为空表示不信任任何转发头，直接使用 TCP 来源地址。生产网关部署时
         * 配置为网关出口地址的正则，禁止使用 {@code .*} 让所有来源都可伪造。
         */
        private String trustedProxyRegex = "";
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
        private boolean enabled;

        /**
         * 批量计数开关：true 时事务内不写检查点，改由回执 countPending
         * 批量应用到 resource_like_count。
         */
        private boolean batchEnabled;

        /** 批量模式有效计数缓存 TTL（秒）；只缓存可丢弃的展示值。 */
        private int effectiveTtlSeconds = 5;

        /** 批量模式有效计数缓存抖动（秒）。 */
        private int effectiveJitterSeconds = 1;

        /** 检查点 base 的基础 TTL（秒）。 */
        private int baseTtlSeconds = 60;

        /** base TTL 随机抖动上限（秒）。 */
        private int baseJitterSeconds = 15;

        /** base 回源租约时长（毫秒）。 */
        private long baseLeaseMillis = 2000;

        /** 排水任务开关；只影响检查点刷新，不影响 delta 实时读写。 */
        private boolean drainEnabled;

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
        private boolean reconcileEnabled;

        /** 对账间隔（毫秒）。 */
        private long reconcileIntervalMs = 3_600_000;

        /** 对账首次延迟（毫秒）。 */
        private long reconcileInitialDelayMs = 300_000;
    }

    /**
     * Stage 4 RocketMQ 异步写入参数。
     *
     * <p>三个开关必须独立：入口关闭后消费者仍可继续消化已受理消息；
     * 消费者关闭时消息留在 Broker 积压，用于故障/积压演练。
     */
    @Data
    public static class Mq {

        /** MQ 入口总开关；false 时 {@code /commands/mq} 返回 50001，不返回 202。 */
        private boolean enabled;

        /** 消费者开关；false 时不启动 RocketMQ 消费线程，消息在 Broker 积压。 */
        private boolean consumerEnabled;

        /** 健康采样开关；false 时管理端状态返回未采样。 */
        private boolean monitorEnabled;

        /** 命令 Topic；与 v1/v2 隔离。 */
        private String topic = "aizhiku-like-command-v3";

        /** 消费组；每个组独立维护消费位点。 */
        private String consumerGroup = "aizhiku-like-apply-v3";

        /** 生产组；只用于发送。 */
        private String producerGroup = "aizhiku-like-producer-v3";

        /** 消息 Tag；协议语义，不是路由必需。 */
        private String tag = "SET_LIKE";

        /** 同步发送超时（毫秒）；超时返回 UNKNOWN，不返回 202。 */
        private long sendTimeoutMs = 3000;

        /** 消费线程数。 */
        private int consumerThreads = 4;

        /** 单批最大消息数；批量事务大小。 */
        private int batchSize = 32;

        /** 最大重投次数；超过后进入 DLQ。 */
        private int maxReconsumeTimes = 8;

        /** 消费组积压告警阈值；仅用于健康快照。 */
        private long maxLag = 10_000;

        /** 健康采样间隔（毫秒）。 */
        private long sampleIntervalMs = 3000;

        /** 健康采样首次延迟（毫秒）。 */
        private long sampleInitialDelayMs = 3000;

        /** 健康快照有效期（毫秒）；超时视为不健康。 */
        private long healthyWindowMs = 10_000;
    }

    /**
     * 回执保留与清理参数。
     */
    @Data
    public static class Receipt {

        /** 终态回执保留天数；必须覆盖前端 pending 与 MQ 重试/DLQ 窗口。 */
        private int retentionDays = 14;

        /** 单批删除行数。 */
        private int cleanupBatchSize = 500;

        /** 单轮最多删除批次数。 */
        private int cleanupMaxBatches = 20;

        /** 清理间隔（毫秒），默认一天。 */
        private long cleanupIntervalMs = 86_400_000L;

        /** 清理首次延迟（毫秒）。 */
        private long cleanupInitialDelayMs = 300_000L;
    }
}
