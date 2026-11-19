package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.like.LikeApplyService;
import com.yzh.aizhikuresourcebackend.service.like.LikeCommandProducer;
import com.yzh.aizhikuresourcebackend.service.like.LikeMqUnavailableException;
import com.yzh.aizhikuresourcebackend.service.like.MqLikeWriteStrategy;
import com.yzh.aizhikuresourcebackend.service.like.MysqlLikeWriteStrategy;
import com.yzh.aizhikuresourcebackend.service.like.RedisLikeWriteStrategy;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 三路写入策略契约：MySQL 委托事务服务，Redis 委托实时计数分支，
 * MQ 只做“发送结果 → 命令状态”的映射，不复制事务裁决。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikeWriteStrategyTest {

    private static final String RID = "b7805c07-ed68-4b1f-a2ca-e04652d0009f";

    private LikeCommand command() {
        return new LikeCommand(1, RID, "10", "picture", "20001", true, "0");
    }

    @Test
    void mysqlStrategyDelegatesToApplyServiceInTransaction() {
        LikeApplyService applyService = mock(LikeApplyService.class);
        LikeProperties properties = new LikeProperties();
        MysqlLikeWriteStrategy strategy = new MysqlLikeWriteStrategy();
        ReflectionTestUtils.setField(strategy, "likeApplyService", applyService);
        ReflectionTestUtils.setField(strategy, "properties", properties);

        LikeCommandResultVO expected = new LikeCommandResultVO(
                RID, LikeCommandStatusEnum.APPLIED, "1", true, true);
        when(applyService.apply(command(), "127.0.0.1", "JUnit", true, false))
                .thenReturn(expected);

        assertSame(expected, strategy.submit(command(), "127.0.0.1", "JUnit"));
        // 策略本身不写库：只验证它把审计参数和批量标记原样传给事务服务。
        verify(applyService).apply(command(), "127.0.0.1", "JUnit", true, false);
        assertEquals(LikeWriteMode.MYSQL, strategy.supportMode());
    }

    @Test
    void mysqlStrategyUsesPendingCountInBatchMode() {
        LikeApplyService applyService = mock(LikeApplyService.class);
        LikeProperties properties = new LikeProperties();
        properties.getCount().setBatchEnabled(true);
        MysqlLikeWriteStrategy strategy = new MysqlLikeWriteStrategy();
        ReflectionTestUtils.setField(strategy, "likeApplyService", applyService);
        ReflectionTestUtils.setField(strategy, "properties", properties);
        when(applyService.apply(command(), "127.0.0.1", "JUnit", false, true))
                .thenReturn(new LikeCommandResultVO(
                        RID, LikeCommandStatusEnum.APPLIED, "1", true, true));

        strategy.submit(command(), "127.0.0.1", "JUnit");

        verify(applyService).apply(command(), "127.0.0.1", "JUnit", false, true);
    }

    @Test
    void redisStrategyDelegatesWithoutDbCountWhenRealtimeEnabled() {
        LikeApplyService applyService = mock(LikeApplyService.class);
        LikeProperties properties = new LikeProperties();
        properties.getCount().setEnabled(true);
        RedisLikeWriteStrategy strategy = new RedisLikeWriteStrategy();
        ReflectionTestUtils.setField(strategy, "likeApplyService", applyService);
        ReflectionTestUtils.setField(strategy, "properties", properties);

        LikeCommandResultVO expected = new LikeCommandResultVO(
                RID, LikeCommandStatusEnum.APPLIED, "1", true, true);
        when(applyService.apply(command(), "127.0.0.1", "JUnit", false, false))
                .thenReturn(expected);

        assertSame(expected, strategy.submit(command(), "127.0.0.1", "JUnit"));
        // 实时计数开启：事务内不写 resource_like_count，提交后写 Redis delta。
        verify(applyService).apply(command(), "127.0.0.1", "JUnit", false, false);
    }

    @Test
    void redisStrategyFallsBackToDbCountWhenRealtimeDisabled() {
        LikeApplyService applyService = mock(LikeApplyService.class);
        LikeProperties properties = new LikeProperties();
        properties.getCount().setEnabled(false);
        RedisLikeWriteStrategy strategy = new RedisLikeWriteStrategy();
        ReflectionTestUtils.setField(strategy, "likeApplyService", applyService);
        ReflectionTestUtils.setField(strategy, "properties", properties);

        LikeCommandResultVO expected = new LikeCommandResultVO(
                RID, LikeCommandStatusEnum.APPLIED, "1", true, true);
        when(applyService.apply(command(), "127.0.0.1", "JUnit", true, false))
                .thenReturn(expected);

        assertSame(expected, strategy.submit(command(), "127.0.0.1", "JUnit"));
        verify(applyService).apply(command(), "127.0.0.1", "JUnit", true, false);
    }

    @Test
    void mqStrategyMapsSendOkToAccepted() {
        LikeCommandProducer producer = mock(LikeCommandProducer.class);
        MqLikeWriteStrategy strategy = new MqLikeWriteStrategy();
        ReflectionTestUtils.setField(strategy, "producer", producer);
        when(producer.send(command())).thenReturn(LikeCommandProducer.SendOutcome.ACCEPTED);

        LikeCommandResultVO result = strategy.submit(command(), "127.0.0.1", "JUnit");

        // ACCEPTED 只表示 Broker 已确认，尚未落库：版本/点赞状态必须为 null。
        assertEquals(LikeCommandStatusEnum.ACCEPTED, result.status());
        assertNull(result.resultVersion());
        assertNull(result.resultLiked());
        assertFalse(result.changed());
        verify(producer).send(command());
    }

    @Test
    void mqStrategyMapsSendUnknownToUnknown() {
        LikeCommandProducer producer = mock(LikeCommandProducer.class);
        MqLikeWriteStrategy strategy = new MqLikeWriteStrategy();
        ReflectionTestUtils.setField(strategy, "producer", producer);
        when(producer.send(command())).thenReturn(LikeCommandProducer.SendOutcome.UNKNOWN);

        LikeCommandResultVO result = strategy.submit(command(), "127.0.0.1", "JUnit");

        // 结果未知不是失败：调用方保留 requestId 轮询回执。
        assertEquals(LikeCommandStatusEnum.UNKNOWN, result.status());
        assertNull(result.resultVersion());
        assertFalse(result.changed());
    }

    @Test
    void mqStrategyPropagatesUnavailable() {
        LikeCommandProducer producer = mock(LikeCommandProducer.class);
        MqLikeWriteStrategy strategy = new MqLikeWriteStrategy();
        ReflectionTestUtils.setField(strategy, "producer", producer);
        when(producer.send(command())).thenThrow(new LikeMqUnavailableException("broker down"));

        assertThrows(LikeMqUnavailableException.class,
                () -> strategy.submit(command(), "127.0.0.1", "JUnit"));
    }

    @Test
    void mqStrategyPropagatesDisabledSwitch() {
        LikeCommandProducer producer = mock(LikeCommandProducer.class);
        MqLikeWriteStrategy strategy = new MqLikeWriteStrategy();
        ReflectionTestUtils.setField(strategy, "producer", producer);
        when(producer.send(command())).thenThrow(
                new BusinessException(ErrorCode.OPERATION_ERROR, "MQ 异步模式未启用"));

        BusinessException e = assertThrows(BusinessException.class,
                () -> strategy.submit(command(), "127.0.0.1", "JUnit"));
        assertEquals(ErrorCode.OPERATION_ERROR.getCode(), e.getCode());
        assertTrue(e.getMessage().contains("未启用"));
    }
}
