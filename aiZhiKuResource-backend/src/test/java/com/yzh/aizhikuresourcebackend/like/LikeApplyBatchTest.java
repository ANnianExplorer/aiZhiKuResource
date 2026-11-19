package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeTargetChecker;
import com.yzh.aizhikuresourcebackend.service.like.LikeApplyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * MQ 批量裁决契约：固定加锁顺序、按原序返回、重放 changed=false。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikeApplyBatchTest {

    /** 两个规范 UUID；targetId 决定排序，requestId 决定结果回填位置。 */
    private static final String REQUEST_A = "a7805c07-ed68-4b1f-a2ca-e04652d0009f";
    private static final String REQUEST_B = "b7805c07-ed68-4b1f-a2ca-e04652d0009f";

    private LikeStore store;
    private LikeTargetChecker targetChecker;
    private LikeApplyService service;

    @BeforeEach
    void setUp() {
        store = mock(LikeStore.class);
        targetChecker = mock(LikeTargetChecker.class);
        service = new LikeApplyService();
        ReflectionTestUtils.setField(service, "store", store);
        ReflectionTestUtils.setField(service, "targetChecker", targetChecker);
    }

    @Test
    void emptyBatch_returnsEmptyWithoutTouchingStore() {
        assertTrue(service.applyBatch(List.of(), null, null, false).isEmpty());
        verifyNoInteractions(store, targetChecker);
    }

    @Test
    void batchSortsByTargetAndReturnsResultsInOriginalOrder() {
        LikeCommand first = command(REQUEST_B, "20002");
        LikeCommand second = command(REQUEST_A, "20001");
        stubSuccessfulApply();

        List<LikeCommandResultVO> results = service.applyBatch(
                List.of(first, second), null, null, false);

        // 返回顺序必须与消息顺序一致，消费者才能用下标对应命令。
        assertEquals(REQUEST_B, results.get(0).requestId());
        assertEquals(REQUEST_A, results.get(1).requestId());
        assertTrue(results.stream().allMatch(r -> r.status() == LikeCommandStatusEnum.APPLIED));

        // 执行顺序按 targetId 排序：20001 先于 20002，降低跨批次锁顺序反转。
        InOrder order = inOrder(store);
        order.verify(store).findReceipt(10L, REQUEST_A);
        order.verify(store).findReceipt(10L, REQUEST_B);
        verify(store, times(2)).advanceState(any(LikeCommand.class), anyBoolean(), anyLong());
    }

    @Test
    void replayInBatchReturnsChangedFalseAndSkipsState() {
        LikeCommand command = command(REQUEST_A, "20001");
        LikeCommandResultVO stored = new LikeCommandResultVO(REQUEST_A,
                LikeCommandStatusEnum.APPLIED, "1", true, true);
        when(store.findReceipt(10L, REQUEST_A))
                .thenReturn(new LikeStore.Receipt(1L, command.hash(), stored));

        LikeCommandResultVO result = service.applyBatch(
                List.of(command), null, null, false).get(0);

        // 重放保留终态、版本与点赞状态，但 changed 必须是 false，避免重复 delta。
        assertEquals(LikeCommandStatusEnum.APPLIED, result.status());
        assertEquals("1", result.resultVersion());
        assertEquals(Boolean.TRUE, result.resultLiked());
        assertFalse(result.changed());
        verify(store, never()).insertProcessingReceipt(any(LikeCommand.class));
        verifyNoInteractions(targetChecker);
    }

    @Test
    void batchModeMarksCountPendingInsteadOfWritingDbCount() {
        stubSuccessfulApply();

        service.applyBatch(List.of(command(REQUEST_A, "20001")), null, null, false, true);

        verify(store).ensureBatchCount("picture", 20001L);
        verify(store, never()).addCount(anyString(), anyLong(), anyInt());
        verify(store).finishReceipt(anyLong(), any(LikeCommandResultVO.class), eq(true));
    }

    /**
     * 让一批命令都能走通“新建回执 → 读状态 → 资源存在 → 版本 CAS”。
     */
    private void stubSuccessfulApply() {
        AtomicLong receiptId = new AtomicLong(1L);
        when(store.findReceipt(anyLong(), anyString())).thenReturn(null);
        when(store.insertProcessingReceipt(any(LikeCommand.class))).thenAnswer(invocation -> {
            LikeCommand command = invocation.getArgument(0);
            return new LikeStore.Receipt(receiptId.getAndIncrement(), command.hash(),
                    LikeCommandResultVO.pending(command.requestId(), LikeCommandStatusEnum.PROCESSING));
        });
        when(store.readOrInitState(any(LikeCommand.class)))
                .thenReturn(new LikeStore.Relation(false, 0L));
        when(targetChecker.canInteract(anyLong(), anyString(), anyLong(), anyBoolean())).thenReturn(true);
        when(store.advanceState(any(LikeCommand.class), anyBoolean(), anyLong())).thenReturn(true);
    }

    /**
     * 构造命令。
     *
     * @param requestId 请求号
     * @param targetId  资源 ID
     * @return 命令
     */
    private static LikeCommand command(String requestId, String targetId) {
        return new LikeCommand(1, requestId, "10", "picture", targetId, true, "0");
    }
}
