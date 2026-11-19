package com.yzh.aizhikuresourcebackend.like;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.service.like.LikeCommandProducer;
import com.yzh.aizhikuresourcebackend.service.like.LikeMqUnavailableException;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessagingException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MQ 生产端语义：SEND_OK→ACCEPTED、非 OK→UNKNOWN、连接失败→503 专用异常。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikeCommandProducerTest {

    private static final String REQUEST_ID = "b7805c07-ed68-4b1f-a2ca-e04652d0009f";
    private static final String DESTINATION = "aizhiku-like-command-v3:SET_LIKE";

    private RocketMQTemplate template;
    private LikeMetrics metrics;
    private LikeCommandProducer producer;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        template = mock(RocketMQTemplate.class);
        metrics = mock(LikeMetrics.class);
        ObjectProvider<RocketMQTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(template);

        producer = new LikeCommandProducer();
        ReflectionTestUtils.setField(producer, "objectMapper", new ObjectMapper());
        LikeProperties properties = new LikeProperties();
        properties.getMq().setEnabled(true);
        ReflectionTestUtils.setField(producer, "properties", properties);
        ReflectionTestUtils.setField(producer, "metrics", metrics);
        ReflectionTestUtils.setField(producer, "templateProvider", provider);
    }

    @Test
    void sendOk_isAccepted() {
        when(template.syncSend(eq(DESTINATION), any(Message.class), eq(3000L)))
                .thenReturn(result(SendStatus.SEND_OK));

        assertEquals(LikeCommandProducer.SendOutcome.ACCEPTED, producer.send(command()));
        verify(metrics).mqSend("ok");
    }

    @Test
    void nonOkStatus_isUnknown() {
        when(template.syncSend(eq(DESTINATION), any(Message.class), eq(3000L)))
                .thenReturn(result(SendStatus.FLUSH_DISK_TIMEOUT));

        // 非 SEND_OK 不能返回 202：消息可能已到 Broker，客户端必须保留 requestId 轮询。
        assertEquals(LikeCommandProducer.SendOutcome.UNKNOWN, producer.send(command()));
        verify(metrics).mqSend("unknown");
    }

    @Test
    void connectionFailure_isUnavailable() {
        when(template.syncSend(anyString(), any(Message.class), anyLong()))
                .thenThrow(new MessagingException("send failed",
                        new MQClientException("nameserver down", null)));

        // 入口不可用必须走 503 专用异常，不能和“结果未知”混用。
        assertThrows(LikeMqUnavailableException.class, () -> producer.send(command()));
        verify(metrics).mqSend("unavailable");
    }

    @Test
    void disabledSwitch_isBusinessErrorAndDoesNotSend() {
        LikeProperties properties = new LikeProperties();
        properties.getMq().setEnabled(false);
        ReflectionTestUtils.setField(producer, "properties", properties);

        BusinessException e = assertThrows(BusinessException.class,
                () -> producer.send(command()));
        assertEquals(ErrorCode.OPERATION_ERROR.getCode(), e.getCode());
    }

    /**
     * 构造发送结果。
     *
     * @param status 发送状态
     * @return 发送结果
     */
    private static SendResult result(SendStatus status) {
        SendResult result = new SendResult();
        result.setSendStatus(status);
        return result;
    }

    /**
     * 构造合法命令。
     *
     * @return 命令
     */
    private static LikeCommand command() {
        return new LikeCommand(1, REQUEST_ID, "10", "picture", "20001", true, "0");
    }
}
