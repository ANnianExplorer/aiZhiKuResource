package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.domain.entity.LikeCommandReceipt;
import com.yzh.aizhikuresourcebackend.mapper.LikeCommandReceiptMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceLikeCountMapper;
import com.yzh.aizhikuresourcebackend.service.like.LikeCountBatchApplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 批量计数应用测试：净增量汇总、零增量校验和缺检查点回滚。
 */
class LikeCountBatchApplierTest {

    private LikeCountBatchApplier applier;

    private LikeCommandReceiptMapper receiptMapper;

    private ResourceLikeCountMapper countMapper;

    @BeforeEach
    void setUp() {
        receiptMapper = mock(LikeCommandReceiptMapper.class);
        countMapper = mock(ResourceLikeCountMapper.class);
        applier = new LikeCountBatchApplier();
        ReflectionTestUtils.setField(applier, "receiptMapper", receiptMapper);
        ReflectionTestUtils.setField(applier, "countMapper", countMapper);
    }

    @Test
    void appliesSignedDeltasAndClearsPendingInOneBatch() {
        LikeCommandReceipt unlike = receipt(1L, 1L, 0);
        LikeCommandReceipt like = receipt(2L, 1L, 1);
        LikeCommandReceipt other = receipt(3L, 2L, 1);
        when(receiptMapper.selectPendingCountsForUpdate(200))
                .thenReturn(List.of(unlike, like, other));
        when(countMapper.countRow("picture", 1L)).thenReturn(1);
        when(countMapper.addSignedCount(eq("picture"), eq(2L), eq(1L))).thenReturn(1);
        when(receiptMapper.clearPending(anyList())).thenReturn(3);

        assertEquals(3, applier.applyPendingBatch(200));

        // 同一目标 +1/-1 净增量为 0，仍要校验检查点存在。
        verify(countMapper).countRow("picture", 1L);
        verify(countMapper).addSignedCount(eq("picture"), eq(2L), eq(1L));
        verify(receiptMapper).clearPending(anyList());
    }

    @Test
    void missingCheckpointRollsBackWithoutClearingPending() {
        when(receiptMapper.selectPendingCountsForUpdate(200))
                .thenReturn(List.of(receipt(1L, 1L, 1)));
        when(countMapper.addSignedCount("picture", 1L, 1L)).thenReturn(0);

        assertThrows(IllegalStateException.class, () -> applier.applyPendingBatch(200));

        verify(receiptMapper, never()).clearPending(anyList());
    }

    private static LikeCommandReceipt receipt(long id, long targetId, int desiredState) {
        LikeCommandReceipt receipt = new LikeCommandReceipt();
        receipt.setId(id);
        receipt.setTargetType("picture");
        receipt.setTargetId(targetId);
        receipt.setDesiredState(desiredState);
        receipt.setCountPending(1);
        return receipt;
    }
}
