package com.yzh.aizhikuresourcebackend.manager.mq;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeMqStatusVO;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.common.message.MessageQueue;
import org.apache.rocketmq.remoting.protocol.admin.ConsumeStats;
import org.apache.rocketmq.remoting.protocol.admin.OffsetWrapper;
import org.apache.rocketmq.remoting.protocol.body.ConsumerConnection;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 点赞消费组健康与积压采样器。
 *
 * <p>只读探针，故意不加 {@code @DistributedScheduledLock}：每个应用实例都应该
 * 知道消费组当前的在线连接与积压；加分布式锁会让其他实例永远看不到数据。
 *
 * <p>采样失败（Broker 抖动、管理客户端未启动）只把快照标记为不健康，
 * 不抛异常、不阻断业务；下一次成功采样自动恢复。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
@Slf4j
@ConditionalOnProperty(prefix = "like.mq", name = "monitor-enabled", havingValue = "true")
public class LikeMqHealthSampler {

    /** 重试队列 Topic 前缀；RocketMQ 的 %RETRY% 队列也计入积压。 */
    private static final String RETRY_TOPIC_PREFIX = "%RETRY%";

    @Resource
    private LikeProperties properties;

    @Resource
    private LikeMetrics metrics;

    @Value("${rocketmq.name-server:127.0.0.1:9876}")
    private String nameServer;

    private volatile DefaultMQAdminExt admin;

    private volatile boolean online;

    private volatile boolean healthy;

    private volatile long lag;

    private volatile long retryLag;

    private volatile long sampledAt;

    /**
     * 尝试启动管理客户端；失败只记录日志，由后续采样重试。
     */
    @PostConstruct
    public void start() {
        ensureStarted();
    }

    /**
     * 应用退出时释放管理客户端。
     */
    @PreDestroy
    public void stop() {
        DefaultMQAdminExt current = admin;
        if (current != null) {
            current.shutdown();
            admin = null;
        }
    }

    /**
     * 定期采样消费组积压与在线连接。
     */
    @Scheduled(fixedDelayString = "${like.mq.sample-interval-ms:3000}",
            initialDelayString = "${like.mq.sample-initial-delay-ms:3000}")
    public void sample() {
        if (!ensureStarted()) {
            healthy = false;
            return;
        }
        LikeProperties.Mq mq = properties.getMq();
        try {
            ConsumeStats stats = admin.examineConsumeStats(mq.getConsumerGroup());
            long mainLag = 0L;
            long retry = 0L;
            for (Map.Entry<MessageQueue, OffsetWrapper> entry : stats.getOffsetTable().entrySet()) {
                OffsetWrapper offset = entry.getValue();
                long diff = Math.max(0L, offset.getBrokerOffset() - offset.getConsumerOffset());
                String topic = entry.getKey().getTopic();
                if (mq.getTopic().equals(topic)) {
                    mainLag += diff;
                } else if (topic != null && topic.startsWith(RETRY_TOPIC_PREFIX)) {
                    retry += diff;
                }
            }
            ConsumerConnection connection = admin.examineConsumerConnectionInfo(mq.getConsumerGroup());
            boolean connected = connection != null
                    && connection.getConnectionSet() != null
                    && !connection.getConnectionSet().isEmpty();
            lag = mainLag;
            retryLag = retry;
            online = connected;
            healthy = connected && mainLag + retry <= mq.getMaxLag();
            sampledAt = System.currentTimeMillis();
            metrics.mqLag(mainLag + retry);
        } catch (Exception e) {
            // Broker 抖动/管理端未就绪：保留上一次数值，但立即标记不健康。
            healthy = false;
            online = false;
            log.debug("点赞 MQ 健康采样失败: group={}", mq.getConsumerGroup(), e);
        }
    }

    /**
     * 返回当前健康快照。
     *
     * <p>采样超过 {@code healthy-window-ms} 未更新时视为不健康：
     * 旧的成功快照不能无限期代表当前消费状态。
     *
     * @return 状态快照
     */
    public LikeMqStatusVO status() {
        LikeProperties.Mq mq = properties.getMq();
        boolean fresh = sampledAt > 0
                && System.currentTimeMillis() - sampledAt <= mq.getHealthyWindowMs();
        return new LikeMqStatusVO(mq.isEnabled(), mq.isConsumerEnabled(), mq.isMonitorEnabled(),
                mq.getTopic(), mq.getConsumerGroup(), online, healthy && fresh,
                lag, retryLag, mq.getMaxLag(), sampledAt);
    }

    /**
     * 懒启动管理客户端；并发采样只启动一次。
     *
     * @return true=客户端可用
     */
    private boolean ensureStarted() {
        if (admin != null) {
            return true;
        }
        synchronized (this) {
            if (admin != null) {
                return true;
            }
            try {
                DefaultMQAdminExt candidate = new DefaultMQAdminExt(2000L);
                candidate.setNamesrvAddr(nameServer);
                candidate.setInstanceName("aizhiku-like-monitor-" + ProcessHandle.current().pid());
                candidate.start();
                admin = candidate;
                log.info("点赞 MQ 健康采样器已启动: nameServer={}", nameServer);
                return true;
            } catch (Exception e) {
                log.warn("点赞 MQ 健康采样器启动失败，稍后重试: nameServer={}", nameServer, e);
                return false;
            }
        }
    }
}
