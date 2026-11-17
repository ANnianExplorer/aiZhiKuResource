package com.yzh.aizhikuresourcebackend.like;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.manager.mq.LikeConsumer;
import com.yzh.aizhikuresourcebackend.service.like.LikeApplyService;
import com.yzh.aizhikuresourcebackend.service.like.LikePostCommitMaintainer;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.common.message.MessageExt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MQ 消费者契约：合法消息落库、坏消息单独回投、事务失败整批重投。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikeConsumerTest {

    private static final String REQUEST_ID = "b7805c07-ed68-4b1f-a2ca-e04652d0009f";

    private ObjectMapper objectMapper;
    private LikeApplyService applyService;
    private LikePostCommitMaintainer maintainer;
    private LikeProperties properties;
    private LikeMetrics metrics;
    private LikeConsumer consumer;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        applyService = mock(LikeApplyService.class);
        maintainer = mock(LikePostCommitMaintainer.class);
        properties = new LikeProperties();
        properties.getCount().setEnabled(true);
        metrics = mock(LikeMetrics.class);

        consumer = new LikeConsumer();
        ReflectionTestUtils.setField(consumer, "objectMapper", objectMapper);
        ReflectionTestUtils.setField(consumer, "likeApplyService", applyService);
        ReflectionTestUtils.setField(consumer, "postCommitMaintainer", maintainer);
        ReflectionTestUtils.setField(consumer, "properties", properties);
        ReflectionTestUtils.setField(consumer, "metrics", metrics);
    }

    @Test
    void validMessage_appliesAndMaintainsAfterCommit() throws Exception {
        LikeCommand command = command();
        LikeCommandResultVO result = new LikeCommandResultVO(REQUEST_ID,
                LikeCommandStatusEnum.APPLIED, "1", true, true);
        when(applyService.applyBatch(anyList(), any(), any(), eq(false)))
                .thenReturn(List.of(result));

        ConsumeConcurrentlyStatus status = consumer.consumeMessage(
                List.of(message(objectMapper.writeValueAsString(command))), null);

        assertEquals(ConsumeConcurrentlyStatus.CONSUME_SUCCESS, status);
        verify(applyService).applyBatch(List.of(command), null, null, false);
        verify(maintainer).maintain(command, LikeWriteMode.MQ, result);
        verify(metrics).mqConsume("success");
    }

    @Test
    void invalidMessage_isRequeuedWithoutBlockingValidOnes() throws Exception {
        DefaultMQPushConsumer nativeConsumer = mock(DefaultMQPushConsumer.class);
        ReflectionTestUtils.setField(consumer, "consumer", nativeConsumer);
        doNothing().when(nativeConsumer).sendMessageBack(any(MessageExt.class), eq(0));
        when(applyService.applyBatch(anyList(), any(), any(), anyBoolean()))
                .thenReturn(List.of());

        MessageExt invalid = message("not-json");

        ConsumeConcurrentlyStatus status = consumer.consumeMessage(List.of(invalid), null);

        assertEquals(ConsumeConcurrentlyStatus.CONSUME_SUCCESS, status);
        // 坏消息不能被静默确认，必须单独回投等待重试/DLQ。
        verify(nativeConsumer).sendMessageBack(invalid, 0);
        verify(maintainer, never()).maintain(any(), any(), any());
    }

    @Test
    void transactionFailure_returnsReconsumeLater() throws Exception {
        LikeCommand command = command();
        when(applyService.applyBatch(anyList(), any(), any(), anyBoolean()))
                .thenThrow(new RuntimeException("db down"));

        ConsumeConcurrentlyStatus status = consumer.consumeMessage(
                List.of(message(objectMapper.writeValueAsString(command))), null);

        assertEquals(ConsumeConcurrentlyStatus.RECONSUME_LATER, status);
        // 事务失败时提交后维护不能执行，避免出现“缓存已更新但数据库回滚”的脏状态。
        verify(maintainer, never()).maintain(any(), any(), any());
        verify(metrics).mqConsume("retry");
    }

    /**
     * 构造一条合法命令。
     *
     * @return 命令
     */
    private static LikeCommand command() {
        return new LikeCommand(1, REQUEST_ID, "10", "picture", "20001", true, "0");
    }

    /**
     * 构造 RocketMQ 消息。
     *
     * @param body 消息体
     * @return 消息
     */
    private static MessageExt message(String body) {
        MessageExt message = new MessageExt();
        message.setBody(body.getBytes(StandardCharsets.UTF_8));
        message.setMsgId("test-msg");
        return message;
    }
}
