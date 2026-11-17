package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.like.LikeApplyService;
import com.yzh.aizhikuresourcebackend.service.like.MqLikeWriteStrategy;
import com.yzh.aizhikuresourcebackend.service.like.MysqlLikeWriteStrategy;
import com.yzh.aizhikuresourcebackend.service.like.RedisLikeWriteStrategy;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 三路写入策略的 Stage 1 契约：MySQL 委托事务服务，Redis/MQ 明确报“未启用”。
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
        MysqlLikeWriteStrategy strategy = new MysqlLikeWriteStrategy();
        ReflectionTestUtils.setField(strategy, "likeApplyService", applyService);

        LikeCommandResultVO expected = new LikeCommandResultVO(
                RID, LikeCommandStatusEnum.APPLIED, "1", true, true);
        when(applyService.apply(command(), "127.0.0.1", "JUnit")).thenReturn(expected);

        assertSame(expected, strategy.submit(command(), "127.0.0.1", "JUnit"));
        // 策略本身不写库：只验证它把审计参数原样传给事务服务。
        verify(applyService).apply(command(), "127.0.0.1", "JUnit");
        assertEquals(LikeWriteMode.MYSQL, strategy.supportMode());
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
        when(applyService.apply(command(), "127.0.0.1", "JUnit", false)).thenReturn(expected);

        assertSame(expected, strategy.submit(command(), "127.0.0.1", "JUnit"));
        // 实时计数开启：事务内不写 resource_like_count，提交后写 Redis delta。
        verify(applyService).apply(command(), "127.0.0.1", "JUnit", false);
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
        when(applyService.apply(command(), "127.0.0.1", "JUnit", true)).thenReturn(expected);

        assertSame(expected, strategy.submit(command(), "127.0.0.1", "JUnit"));
        verify(applyService).apply(command(), "127.0.0.1", "JUnit", true);
    }

    @Test
    void mqStrategyIsReservedInStage1() {
        MqLikeWriteStrategy strategy = new MqLikeWriteStrategy();
        BusinessException e = assertThrows(BusinessException.class,
                () -> strategy.submit(command(), "127.0.0.1", "JUnit"));
        assertEquals(ErrorCode.OPERATION_ERROR.getCode(), e.getCode());
        assertTrue(e.getMessage().contains("Stage 4"));
    }
}
