package com.yzh.aizhikuresourcebackend.manager.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.service.like.LikeApplyService;
import com.yzh.aizhikuresourcebackend.service.like.LikePostCommitMaintainer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyContext;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.MessageExt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 点赞命令批量消费者。
 *
 * <p>使用原生 {@link DefaultMQPushConsumer} 而不是 Spring 的
 * {@code @RocketMQMessageListener}：后者不暴露批量回调，无法把一批消息放进
 * 同一个数据库事务。批量事务显著减少提交次数，也让“同批重叠目标”按固定顺序加锁。
 *
 * <p>失败语义（决策 D32）：
 * <ul>
 *   <li>数据库/事务异常 → {@code RECONSUME_LATER}，Broker 重投；</li>
 *   <li>单条消息解析/校验失败 → {@code sendMessageBack} 单独重试，
 *       不拖累同批合法消息；超过重试次数进入 DLQ；</li>
 *   <li>重复消息 → 回执幂等，重放返回 {@code changed=false}，不重复追加计数；</li>
 *   <li>乱序消息 → {@code expectedVersion} CAS 失败转 CONFLICT。</li>
 * </ul>
 *
 * <p>消费者启动失败只记录日志，不阻断应用启动：MySQL/Redis 对照入口仍可用，
 * 管理端健康检查会显示 offline，修复 Topic/Group 后重启即可恢复消费。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
@Slf4j
@ConditionalOnProperty(prefix = "like.mq", name = "consumer-enabled", havingValue = "true")
public class LikeConsumer implements MessageListenerConcurrently {

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private LikeApplyService likeApplyService;

    @Resource
    private LikePostCommitMaintainer postCommitMaintainer;

    @Resource
    private LikeProperties properties;

    @Resource
    private LikeMetrics metrics;

    @Value("${rocketmq.name-server:127.0.0.1:9876}")
    private String nameServer;

    private DefaultMQPushConsumer consumer;

    private volatile boolean started;

    /**
     * 启动原生消费者。
     *
     * <p>Topic/Group 必须提前创建（Broker 关闭了自动创建）；不存在时
     * {@code start()} 抛 {@link MQClientException}，这里记录明确错误，
     * 让应用继续提供同步对照入口，而不是整体启动失败。
     */
    @PostConstruct
    public void start() {
        LikeProperties.Mq mq = properties.getMq();
        try {
            consumer = new DefaultMQPushConsumer(mq.getConsumerGroup());
            consumer.setNamesrvAddr(nameServer);
            consumer.setInstanceName("aizhiku-like-consumer-" + ProcessHandle.current().pid());
            consumer.setConsumeThreadMin(mq.getConsumerThreads());
            consumer.setConsumeThreadMax(mq.getConsumerThreads());
            consumer.setConsumeMessageBatchMaxSize(mq.getBatchSize());
            consumer.setPullBatchSize(mq.getBatchSize());
            consumer.setMaxReconsumeTimes(mq.getMaxReconsumeTimes());
            consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
            consumer.subscribe(mq.getTopic(), mq.getTag());
            consumer.registerMessageListener(this);
            consumer.start();
            started = true;
            log.info("点赞 MQ 消费者已启动: group={}, topic={}, tag={}, threads={}, batch={}",
                    mq.getConsumerGroup(), mq.getTopic(), mq.getTag(),
                    mq.getConsumerThreads(), mq.getBatchSize());
        } catch (Exception e) {
            // 除了 MQClientException（Topic/Group 不存在、NameServer 不可达），客户端
            // 还可能在初始化阶段抛运行时异常；统一降级为“消费者离线”，不阻断应用启动。
            started = false;
            // 启动半途失败可能已创建客户端线程，尽量关闭；关闭失败只记日志。
            try {
                if (consumer != null) {
                    consumer.shutdown();
                }
            } catch (Exception shutdownError) {
                log.warn("点赞 MQ 消费者启动失败后的清理也失败", shutdownError);
            }
            log.error("点赞 MQ 消费者启动失败，/commands/mq 仍可受理但不会被消费: group={}, topic={}",
                    mq.getConsumerGroup(), mq.getTopic(), e);
        }
    }

    /**
     * 应用退出时关闭消费者连接。
     */
    @PreDestroy
    public void stop() {
        if (consumer != null && started) {
            consumer.shutdown();
            started = false;
        }
    }

    /**
     * 解析一批消息并在单事务内裁决。
     *
     * @param messages Broker 推送的消息
     * @param context  并发消费上下文（本实现不使用）
     * @return 消费状态
     */
    @Override
    public ConsumeConcurrentlyStatus consumeMessage(List<MessageExt> messages,
                                                    ConsumeConcurrentlyContext context) {
        long startNanos = System.nanoTime();
        List<LikeCommand> valid = new ArrayList<>(messages.size());
        List<MessageExt> invalid = new ArrayList<>();
        for (MessageExt message : messages) {
            collect(message, valid, invalid);
        }

        if (!invalid.isEmpty()) {
            metrics.mqConsume("invalid");
        }

        try {
            // 批量模式只记录 countPending；旧实时计数关闭时才回退事务内 MySQL 计数。
            boolean batch = properties.getCount().isBatchEnabled();
            boolean updateDbCount = !batch && !properties.getCount().isEnabled();
            List<LikeCommandResultVO> results = likeApplyService.applyBatch(
                    valid, null, null, updateDbCount, batch);

            // applyBatch 返回时事务代理已经提交。提交后副作用单独 try/catch：
            // 缓存/计数失败不能让 Broker 重投已经落库的命令。
            try {
                for (int i = 0; i < valid.size(); i++) {
                    postCommitMaintainer.maintain(valid.get(i), LikeWriteMode.MQ, results.get(i));
                }
            } catch (Exception e) {
                log.warn("点赞 MQ 提交后维护失败，命令已落库，不回滚: size={}", valid.size(), e);
            }

            for (LikeCommandResultVO result : results) {
                if (result.status() == LikeCommandStatusEnum.KEY_REUSED) {
                    log.warn("点赞消息请求号冲突: requestId={}", result.requestId());
                }
            }

            // 坏消息单独回投：合法消息已经提交，不能因为一条坏消息整批重投。
            if (!requeueInvalid(invalid)) {
                return ConsumeConcurrentlyStatus.RECONSUME_LATER;
            }

            metrics.mqConsume("success");
            if (!valid.isEmpty()) {
                metrics.mqBatch(valid.size(), (System.nanoTime() - startNanos) / 1_000_000L);
            }
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        } catch (Exception e) {
            metrics.mqConsume("retry");
            log.warn("点赞消费批次需重投: messages={}, valid={}, invalid={}",
                    messages.size(), valid.size(), invalid.size(), e);
            return ConsumeConcurrentlyStatus.RECONSUME_LATER;
        }
    }

    /**
     * 解析并校验单条消息；失败时放入 invalid，等待单独回投。
     *
     * @param message Broker 消息
     * @param valid   合法命令收集器
     * @param invalid 坏消息收集器
     */
    private void collect(MessageExt message, List<LikeCommand> valid, List<MessageExt> invalid) {
        try {
            LikeCommand command = objectMapper.readValue(message.getBody(), LikeCommand.class);
            if (command == null) {
                throw new IllegalArgumentException("点赞消息为空");
            }
            command.validate();
            valid.add(command);
        } catch (IOException | RuntimeException e) {
            log.warn("点赞消息无法解析或校验，msgId={}, keys={}",
                    message.getMsgId(), message.getKeys(), e);
            invalid.add(message);
        }
    }

    /**
     * 把坏消息交回 Broker 重试。
     *
     * @param invalid 坏消息
     * @return true=全部回投成功；false=至少一条回投失败，需要整批重投兜底
     */
    private boolean requeueInvalid(List<MessageExt> invalid) {
        if (invalid.isEmpty()) {
            return true;
        }
        boolean allRequeued = true;
        for (MessageExt message : invalid) {
            try {
                // delayLevel=0：按 Broker 默认重试策略立即重试；超过最大次数进 DLQ。
                consumer.sendMessageBack(message, 0);
            } catch (Exception e) {
                allRequeued = false;
                log.warn("点赞坏消息回投失败，等待整批重投: msgId={}", message.getMsgId(), e);
            }
        }
        return allRequeued;
    }
}
