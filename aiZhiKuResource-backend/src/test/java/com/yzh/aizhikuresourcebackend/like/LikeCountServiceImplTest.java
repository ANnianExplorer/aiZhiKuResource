package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceLikeCount;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountAggregateVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountReconcileVO;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCountStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.mapper.ResourceInteractionMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceLikeCountMapper;
import com.yzh.aizhikuresourcebackend.service.impl.LikeCountServiceImpl;
import com.yzh.aizhikuresourcebackend.service.like.LikeCountBatchApplier;
import com.yzh.aizhikuresourcebackend.service.like.LikeCountBatchApplyResult;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Stage 3 实时计数服务测试。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikeCountServiceImplTest {

    private LikeCountStore countStore;
    private LikeCacheStore cacheStore;
    private LikeStore likeStore;
    private LikeCountBatchApplier batchApplier;
    private ResourceLikeCountMapper countMapper;
    private ResourceInteractionMapper interactionMapper;
    private LikeProperties properties;
    private LikeCountServiceImpl service;

    @BeforeEach
    void setUp() {
        countStore = mock(LikeCountStore.class);
        cacheStore = mock(LikeCacheStore.class);
        likeStore = mock(LikeStore.class);
        batchApplier = mock(LikeCountBatchApplier.class);
        countMapper = mock(ResourceLikeCountMapper.class);
        interactionMapper = mock(ResourceInteractionMapper.class);
        properties = new LikeProperties();
        properties.getCount().setEnabled(true);
        properties.getCount().setDrainEnabled(true);
        properties.getCount().setReconcileEnabled(true);

        service = new LikeCountServiceImpl();
        ReflectionTestUtils.setField(service, "countStore", countStore);
        ReflectionTestUtils.setField(service, "cacheStore", cacheStore);
        ReflectionTestUtils.setField(service, "likeStore", likeStore);
        ReflectionTestUtils.setField(service, "properties", properties);
        ReflectionTestUtils.setField(service, "batchApplier", batchApplier);
        ReflectionTestUtils.setField(service, "countMapper", countMapper);
        ReflectionTestUtils.setField(service, "interactionMapper", interactionMapper);
        ReflectionTestUtils.setField(service, "metrics", mock(LikeMetrics.class));
        ReflectionTestUtils.setField(service, "meterRegistry", mock(MeterRegistry.class));
    }

    @Test
    void getCount_baseHit_addsDelta() {
        when(countStore.getBase("picture", 1L)).thenReturn(OptionalLong.of(10L));
        when(countStore.getDelta("picture", 1L)).thenReturn(OptionalLong.of(2L));

        assertEquals(12L, service.getCount("picture", 1L));
        verify(likeStore, never()).count("picture", 1L);
    }

    @Test
    void getCount_baseMiss_loadsCheckpointWithLease() {
        when(countStore.getBase("picture", 1L)).thenReturn(OptionalLong.empty());
        when(countStore.tryAcquireBaseLease(eq("picture"), eq(1L), anyLong())).thenReturn(true);
        when(likeStore.count("picture", 1L)).thenReturn(7L);
        when(countStore.getDelta("picture", 1L)).thenReturn(OptionalLong.empty());

        assertEquals(7L, service.getCount("picture", 1L));
        verify(countStore).putBaseIfAbsent(eq("picture"), eq(1L), eq(7L), anyInt());
    }

    @Test
    void getCount_disabled_readsDbDirectly() {
        properties.getCount().setEnabled(false);
        when(likeStore.count("picture", 1L)).thenReturn(3L);

        assertEquals(3L, service.getCount("picture", 1L));
        verifyNoInteractions(countStore);
    }

    @Test
    void getCount_batchEnabled_readsEffectiveSnapshotAndFillsCache() {
        properties.getCount().setBatchEnabled(true);
        when(cacheStore.getCount("picture", 1L)).thenReturn(OptionalLong.empty());
        when(cacheStore.tryAcquireCountLease("picture", 1L)).thenReturn(true);
        when(countMapper.selectEffectiveCount("picture", 1L)).thenReturn(5L);

        assertEquals(5L, service.getCount("picture", 1L));

        verify(cacheStore).putCount("picture", 1L, 5L,
                properties.getCount().getEffectiveTtlSeconds(),
                properties.getCount().getEffectiveJitterSeconds());
    }

    @Test
    void addDelta_disabled_isNoop() {
        properties.getCount().setEnabled(false);

        service.addDelta("picture", 1L, 1);

        verifyNoInteractions(countStore);
    }

    @Test
    void drainOnce_noDelta_returnsTrue() {
        mockEmptyDrain();

        assertTrue(service.drainOnce());
        verify(batchApplier, never()).applyBatch(anyString(), anyMap());
    }

    @Test
    void drainOnce_appliesBatchAndAcksWal() {
        mockEmptyRecovery();
        when(countStore.scanDeltaFields(anyInt()))
                .thenReturn(Set.of("picture:1"))
                .thenReturn(Set.of());
        when(countStore.hasBase("picture", 1L)).thenReturn(true);
        when(countStore.takeDelta(eq("picture"), eq(1L), anyString(), anyInt()))
                .thenReturn(LikeCountStore.TakeResult.taken(2L));
        when(countStore.readWal(anyString())).thenReturn(Map.of("picture:1", 2L));
        when(batchApplier.applyBatch(anyString(), anyMap()))
                .thenReturn(LikeCountBatchApplyResult.APPLIED);
        when(countStore.hasWal()).thenReturn(false);

        assertTrue(service.drainOnce());
        verify(batchApplier).applyBatch(anyString(), anyMap());
        verify(countStore).deleteWal(anyString());
    }

    @Test
    void drainOnce_applyFails_keepsWal() {
        mockEmptyRecovery();
        when(countStore.scanDeltaFields(anyInt()))
                .thenReturn(Set.of("picture:1"))
                .thenReturn(Set.of());
        when(countStore.hasBase("picture", 1L)).thenReturn(true);
        when(countStore.takeDelta(eq("picture"), eq(1L), anyString(), anyInt()))
                .thenReturn(LikeCountStore.TakeResult.taken(2L));
        when(countStore.readWal(anyString())).thenReturn(Map.of("picture:1", 2L));
        when(batchApplier.applyBatch(anyString(), anyMap()))
                .thenThrow(new RuntimeException("db down"));

        assertFalse(service.drainOnce());
        verify(countStore, never()).deleteWal(anyString());
    }

    @Test
    void reconcile_cleanReport() {
        mockEmptyDrain();
        when(interactionMapper.aggregateLikeCounts()).thenReturn(List.of(aggregate(1L, 3L)));
        when(countMapper.selectList(any())).thenReturn(List.of(countRow(1L, 3L)));
        when(countStore.scanDeltaFields(0)).thenReturn(Set.of());
        when(countStore.hasDelta("picture", 1L)).thenReturn(false);

        LikeCountReconcileVO report = service.reconcile();

        assertEquals("CLEAN", report.getStatus());
        assertEquals(1, report.getScanned());
        assertEquals(0, report.getUpdated());
        verify(countMapper, never()).setCount(anyString(), anyLong(), anyLong());
    }

    @Test
    void reconcile_fixesMismatch() {
        mockEmptyDrain();
        when(interactionMapper.aggregateLikeCounts()).thenReturn(List.of(aggregate(1L, 3L)));
        when(countMapper.selectList(any())).thenReturn(List.of(countRow(1L, 1L)));
        when(countStore.scanDeltaFields(0)).thenReturn(Set.of());
        when(countStore.hasDelta("picture", 1L)).thenReturn(false);

        LikeCountReconcileVO report = service.reconcile();

        assertEquals("FIXED", report.getStatus());
        assertEquals(1, report.getUpdated());
        assertEquals(2L, report.getDiffAbsSum());
        verify(countMapper).setCount("picture", 1L, 3L);
        verify(countStore).deleteBase("picture", 1L);
    }

    @Test
    void reconcile_skipsResourceWithPendingDelta() {
        mockEmptyDrain();
        when(interactionMapper.aggregateLikeCounts()).thenReturn(List.of(aggregate(1L, 3L)));
        when(countMapper.selectList(any())).thenReturn(List.of(countRow(1L, 1L)));
        when(countStore.scanDeltaFields(0)).thenReturn(Set.of());
        when(countStore.hasDelta("picture", 1L)).thenReturn(true);

        LikeCountReconcileVO report = service.reconcile();

        assertEquals("CLEAN", report.getStatus());
        assertEquals(1, report.getSkippedPending());
        verify(countMapper, never()).setCount(anyString(), anyLong(), anyLong());
    }

    private void mockEmptyDrain() {
        mockEmptyRecovery();
        when(countStore.scanDeltaFields(anyInt())).thenReturn(Set.of());
        when(countStore.hasWal()).thenReturn(false);
    }

    private void mockEmptyRecovery() {
        when(countStore.scanWalKeys(anyInt())).thenReturn(List.of());
        when(countStore.hasWal()).thenReturn(false);
    }

    private static LikeCountAggregateVO aggregate(long id, long total) {
        LikeCountAggregateVO vo = new LikeCountAggregateVO();
        vo.setTargetType("picture");
        vo.setTargetId(id);
        vo.setTotal(total);
        return vo;
    }

    private static ResourceLikeCount countRow(long id, long count) {
        ResourceLikeCount row = new ResourceLikeCount();
        row.setTargetType("picture");
        row.setTargetId(id);
        row.setLikeCount(count);
        return row;
    }
}
