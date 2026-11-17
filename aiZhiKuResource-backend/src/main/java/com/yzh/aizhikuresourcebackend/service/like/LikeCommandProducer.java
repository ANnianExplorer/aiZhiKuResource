package com.yzh.aizhikuresourcebackend.service.like;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.constant.LikeMqConstant;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.exception.MQBrokerException;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.remoting.exception.RemotingConnectException;
import org.apache.rocketmq.remoting.protocol.ResponseCode;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.apache.rocketmq.spring.support.RocketMQHeaders;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

/**
 * 点赞命令生产端。
 *
 * <p>只负责“把命令交给 Broker”，不做回执幂等和版本裁决；这些规则只在
 * {@link LikeApplyService} 中实现，MQ 路径与同步路径共用同一套。
 *
 * <p>发送语义（决策 D27）：
 * <ul>
 *   <li>{@code SEND_OK} → {@link SendOutcome#ACCEPTED}，调用方返回 202；</li>
 *   <li>其他 SendStatus / 超时 → {@link SendOutcome#UNKNOWN}，调用方返回 200，
 *       客户端保留 requestId 轮询回执；</li>
 *   <li>连接失败 / Topic 不存在 / 生产者未启动 → {@link LikeMqUnavailableException}，
 *       调用方返回 HTTP 503，绝不谎报 202。</li>
 * </ul>
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
@Slf4j
public class LikeCommandProducer {

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private LikeProperties properties;

    @Resource
    private LikeMetrics metrics;

    /**
     * 用 ObjectProvider 延迟获取：starter 未配置时应用仍可启动，
     * MQ 入口明确返回 503，而不是让整个应用因为 Broker 缺失起不来。
     */
    @Resource
    private ObjectProvider<RocketMQTemplate> templateProvider;

    /**
     * 发送结果。
     */
    public enum SendOutcome {

        /** Broker 已确认受理（SEND_OK）。 */
        ACCEPTED,

        /** 发送结果未知；消息可能已到达，不能当作失败，也不能返回 202。 */
        UNKNOWN
    }

    /**
     * 同步发送一条点赞命令。
     *
     * <p>使用同步发送而不是异步：202 的语义是“Broker 已确认受理”，
     * 异步发送在回调前无法给出这个确认边界。
     *
     * @param command 已通过准入的命令
     * @return 发送结果
     * @throws LikeMqUnavailableException Broker 不可用/未配置
     * @throws BusinessException          MQ 入口关闭或消息序列化失败
     */
    public SendOutcome send(LikeCommand command) {
        LikeProperties.Mq mq = properties.getMq();
        if (!mq.isEnabled()) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "MQ 异步模式未启用");
        }

        RocketMQTemplate template = templateProvider.getIfAvailable();
        if (template == null) {
            metrics.mqSend("unavailable");
            throw new LikeMqUnavailableException("RocketMQ 生产者未配置");
        }

        Message<String> message;
        try {
            message = MessageBuilder.withPayload(objectMapper.writeValueAsString(command))
                    // 消息键用于运维按用户/请求号定位；不参与消费幂等，幂等仍由回执唯一键保证。
                    .setHeader(RocketMQHeaders.KEYS,
                            command.userId() + LikeMqConstant.KEY_SEPARATOR + command.requestId())
                    .build();
        } catch (JsonProcessingException e) {
            // 序列化失败属于本地参数问题，消息没有发出，可以安全返回失败。
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "点赞命令序列化失败");
        }

        String destination = mq.getTopic() + ":" + mq.getTag();
        try {
            SendResult result = template.syncSend(destination, message, mq.getSendTimeoutMs());
            if (result == null || result.getSendStatus() != SendStatus.SEND_OK) {
                metrics.mqSend("unknown");
                log.warn("点赞消息发送结果未知: requestId={}, status={}",
                        command.requestId(), result == null ? "null" : result.getSendStatus());
                return SendOutcome.UNKNOWN;
            }
            metrics.mqSend("ok");
            return SendOutcome.ACCEPTED;
        } catch (MessagingException e) {
            return handleSendFailure(command, e);
        } catch (RuntimeException e) {
            // starter 未启动/被关闭等非 MessagingException 的运行时异常，同样按可用性分类。
            return handleSendFailure(command, e);
        }
    }

    /**
     * 把发送异常归类为“不可用（503）”或“结果未知（200）”。
     *
     * @param command 当前命令
     * @param error   发送异常
     * @return 未知结果
     * @throws LikeMqUnavailableException 连接失败/Topic 不存在/生产者未启动
     */
    private SendOutcome handleSendFailure(LikeCommand command, RuntimeException error) {
        if (isUnavailable(error)) {
            metrics.mqSend("unavailable");
            throw new LikeMqUnavailableException("RocketMQ 不可用", error);
        }
        if (hasInterruptedCause(error)) {
            Thread.currentThread().interrupt();
        }
        metrics.mqSend("unknown");
        log.warn("点赞消息发送结果未知: requestId={}", command.requestId(), error);
        return SendOutcome.UNKNOWN;
    }

    /**
     * 判断异常链是否表示“Broker/生产者不可用”。
     *
     * <p>超时（RemotingTooMuchRequestException）不算不可用：消息可能已经写入
     * Broker，只是确认丢失，必须返回 UNKNOWN 让客户端轮询。
     *
     * @param error 发送异常
     * @return true=应当返回 503
     */
    private boolean isUnavailable(Throwable error) {
        Throwable cursor = error;
        while (cursor != null) {
            if (cursor instanceof RemotingConnectException || cursor instanceof MQClientException) {
                return true;
            }
            if (cursor instanceof MQBrokerException brokerException) {
                int code = brokerException.getResponseCode();
                if (code == ResponseCode.TOPIC_NOT_EXIST
                        || code == ResponseCode.SUBSCRIPTION_GROUP_NOT_EXIST
                        || code == ResponseCode.SERVICE_NOT_AVAILABLE) {
                    return true;
                }
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    /**
     * 判断异常链是否包含线程中断。
     *
     * @param error 发送异常
     * @return true=需要恢复中断标记
     */
    private boolean hasInterruptedCause(Throwable error) {
        Throwable cursor = error;
        while (cursor != null) {
            if (cursor instanceof InterruptedException) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }
}
