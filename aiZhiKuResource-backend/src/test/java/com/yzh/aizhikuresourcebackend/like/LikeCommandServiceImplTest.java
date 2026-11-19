package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.LikeCommandRequest;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeStateVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.manager.like.LikeAdmission;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeTargetChecker;
import com.yzh.aizhikuresourcebackend.service.LikeCountService;
import com.yzh.aizhikuresourcebackend.service.impl.LikeCommandServiceImpl;
import com.yzh.aizhikuresourcebackend.service.like.LikePostCommitMaintainer;
import com.yzh.aizhikuresourcebackend.service.like.LikeWriteStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 点赞命令服务的读缓存接入与写后缓存维护测试。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikeCommandServiceImplTest {

    private static final String REQUEST_ID = "b7805c07-ed68-4b1f-a2ca-e04652d0009f";

    private LikeStore store;
    private LikeCacheStore cache;
    private LikeAdmission admission;
    private LikeMetrics metrics;
    private LikeCountService countService;
    private LikePostCommitMaintainer maintainer;
    private LikeProperties properties;
    private LikeCommandServiceImpl service;

    @BeforeEach
    void setUp() {
        store = mock(LikeStore.class);
        cache = mock(LikeCacheStore.class);
        admission = mock(LikeAdmission.class);
        metrics = mock(LikeMetrics.class);
        countService = mock(LikeCountService.class);
        maintainer = mock(LikePostCommitMaintainer.class);
        properties = new LikeProperties();
        // 默认先关闭实时计数，让 Stage 2 的原有读缓存用例保持原语义；
        // 实时计数用例在方法内单独打开。
        properties.getCount().setEnabled(false);

        service = new LikeCommandServiceImpl();
        ReflectionTestUtils.setField(service, "store", store);
        LikeTargetChecker targetChecker = mock(LikeTargetChecker.class);
        when(targetChecker.canInteract(10L, "picture", 20001L, false)).thenReturn(true);
        ReflectionTestUtils.setField(service, "targetChecker", targetChecker);
        ReflectionTestUtils.setField(service, "cacheStore", cache);
        ReflectionTestUtils.setField(service, "admission", admission);
        ReflectionTestUtils.setField(service, "metrics", metrics);
        ReflectionTestUtils.setField(service, "likeCountService", countService);
        ReflectionTestUtils.setField(service, "properties", properties);
        ReflectionTestUtils.setField(service, "postCommitMaintainer", maintainer);
        ReflectionTestUtils.setField(service, "likeWriteStrategies", List.of());
    }

    @Test
    void inaccessibleStateDoesNotReadCacheOrInitializeCount() {
        assertThrows(BusinessException.class, () -> service.findState(99L, "picture", "20001"));

        verifyNoInteractions(cache, store, countService);
    }

    @Test
    void findState_cacheHit_skipsDatabase() {
        when(cache.getState(10L, "picture", 20001L))
                .thenReturn(Optional.of(new LikeCacheStore.CachedState(7L, true)));
        when(cache.getCount("picture", 20001L)).thenReturn(OptionalLong.of(42L));

        LikeStateVO vo = service.findState(10L, "picture", "20001");

        assertTrue(vo.liked());
        assertEquals("7", vo.version());
        assertEquals("42", vo.likeCount());
        verifyNoInteractions(store);
        verify(metrics).cache("state", "hit");
        verify(metrics).cache("count", "hit");
    }

    @Test
    void findState_cacheMiss_readsDbAndBackfills() {
        when(cache.getState(10L, "picture", 20001L)).thenReturn(Optional.empty());
        when(cache.getCount("picture", 20001L)).thenReturn(OptionalLong.empty());
        when(cache.tryAcquireCountLease("picture", 20001L)).thenReturn(true);
        when(store.relation(10L, "picture", 20001L)).thenReturn(new LikeStore.Relation(false, 0L));
        when(store.count("picture", 20001L)).thenReturn(3L);

        LikeStateVO vo = service.findState(10L, "picture", "20001");

        assertEquals("0", vo.version());
        assertEquals("3", vo.likeCount());
        verify(cache).putState(10L, "picture", 20001L, 0L, false);
        verify(cache).putCount("picture", 20001L, 3L);
        verify(metrics).cache("state", "miss");
        verify(metrics).cache("count", "miss");
    }

    @Test
    void findState_leaseSkipped_readsDbWithoutBackfill() {
        when(cache.getState(10L, "picture", 20001L)).thenReturn(Optional.empty());
        when(cache.getCount("picture", 20001L)).thenReturn(OptionalLong.empty());
        when(cache.tryAcquireCountLease("picture", 20001L)).thenReturn(false);
        when(store.relation(10L, "picture", 20001L)).thenReturn(new LikeStore.Relation(true, 4L));
        when(store.count("picture", 20001L)).thenReturn(8L);

        LikeStateVO vo = service.findState(10L, "picture", "20001");

        assertEquals("8", vo.likeCount());
        verify(cache, never()).putCount(anyString(), anyLong(), anyLong());
        verify(metrics).cache("count", "lease_skip");
    }

    @Test
    void submit_applied_writesStateAndDeletesCount() {
        LikeWriteStrategy strategy = mock(LikeWriteStrategy.class);
        when(strategy.supportMode()).thenReturn(LikeWriteMode.MYSQL);
        when(strategy.submit(any(), anyString(), anyString())).thenReturn(
                new LikeCommandResultVO(REQUEST_ID, LikeCommandStatusEnum.APPLIED, "1", true, true));
        ReflectionTestUtils.setField(service, "likeWriteStrategies", List.of(strategy));

        LikeCommandRequest request = new LikeCommandRequest(
                REQUEST_ID, "picture", "20001", true, "0");
        LikeCommandResultVO result = service.submit(10L, request, LikeWriteMode.MYSQL, "1.1.1.1", "JUnit");

        assertEquals(LikeCommandStatusEnum.APPLIED, result.status());
        verify(admission).check(10L, "1.1.1.1");
        // 提交后缓存/计数维护已抽到共享组件；服务只负责把原始命令和结果交给它。
        verify(maintainer).maintain(any(LikeCommand.class), eq(LikeWriteMode.MYSQL), eq(result));
        verify(metrics).command(LikeWriteMode.MYSQL, LikeCommandStatusEnum.APPLIED);
    }

    @Test
    void submit_conflict_warmsStateWithoutDeletingCount() {
        LikeWriteStrategy strategy = mock(LikeWriteStrategy.class);
        when(strategy.supportMode()).thenReturn(LikeWriteMode.MYSQL);
        when(strategy.submit(any(), anyString(), anyString())).thenReturn(
                new LikeCommandResultVO(REQUEST_ID, LikeCommandStatusEnum.CONFLICT, "5", false, false));
        ReflectionTestUtils.setField(service, "likeWriteStrategies", List.of(strategy));

        LikeCommandRequest request = new LikeCommandRequest(
                REQUEST_ID, "picture", "20001", true, "0");
        LikeCommandResultVO result = service.submit(10L, request, LikeWriteMode.MYSQL, "1.1.1.1", "JUnit");

        verify(maintainer).maintain(any(LikeCommand.class), eq(LikeWriteMode.MYSQL), eq(result));
    }

    @Test
    void submit_rateLimited_doesNotCallStrategy() {
        LikeWriteStrategy strategy = mock(LikeWriteStrategy.class);
        ReflectionTestUtils.setField(service, "likeWriteStrategies", List.of(strategy));
        doThrow(new BusinessException(ErrorCode.OPERATION_ERROR, "too many"))
                .when(admission).check(10L, "1.1.1.1");

        LikeCommandRequest request = new LikeCommandRequest(
                REQUEST_ID, "picture", "20001", true, "0");
        assertThrows(BusinessException.class,
                () -> service.submit(10L, request, LikeWriteMode.MYSQL, "1.1.1.1", "JUnit"));
        verifyNoInteractions(strategy);
    }

    @Test
    void toggleSync_rateLimited_doesNotReadRelation() {
        doThrow(new BusinessException(ErrorCode.OPERATION_ERROR, "too many"))
                .when(admission).check(10L, "1.1.1.1");

        assertThrows(BusinessException.class,
                () -> service.toggleSync(10L, "picture", 20001L, "1.1.1.1", "JUnit"));

        // 旧接口同样必须先限流：被挡的洪峰不能先打一次 MySQL 读关系。
        verifyNoInteractions(store);
    }

    @Test
    void toggleSyncRejectsInaccessibleResourceBeforeReadingRelation() {
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.toggleSync(99L, "picture", 20001L, "127.0.0.1", "JUnit"));

        assertEquals(ErrorCode.NOT_FOUND_ERROR.getCode(), error.getCode());
        verifyNoInteractions(store, cache, countService, maintainer);
    }

    @Test
    void toggleSync_admitsOnlyOnce() {
        LikeWriteStrategy strategy = mock(LikeWriteStrategy.class);
        when(strategy.supportMode()).thenReturn(LikeWriteMode.MYSQL);
        when(strategy.submit(any(), anyString(), anyString())).thenReturn(
                new LikeCommandResultVO(REQUEST_ID, LikeCommandStatusEnum.APPLIED, "1", true, true));
        ReflectionTestUtils.setField(service, "likeWriteStrategies", List.of(strategy));
        when(store.relation(10L, "picture", 20001L))
                .thenReturn(new LikeStore.Relation(false, 0L));

        LikeCommandResultVO result = service.toggleSync(10L, "picture", 20001L, "1.1.1.1", "JUnit");

        assertEquals(LikeCommandStatusEnum.APPLIED, result.status());
        assertTrue(result.resultLiked());
        // 抽取 execute 后旧接口不能重复扣一次限流额度。
        verify(admission, times(1)).check(10L, "1.1.1.1");
        verify(maintainer, times(1))
                .maintain(any(LikeCommand.class), eq(LikeWriteMode.MYSQL), eq(result));
    }

    @Test
    void findState_realtimeCount_usesCountService() {
        properties.getCount().setEnabled(true);
        when(cache.getState(10L, "picture", 20001L))
                .thenReturn(Optional.of(new LikeCacheStore.CachedState(3L, true)));
        when(countService.getCount("picture", 20001L)).thenReturn(9L);

        LikeStateVO vo = service.findState(10L, "picture", "20001");

        assertEquals("9", vo.likeCount());
        verify(countService).getCount("picture", 20001L);
        verify(cache, never()).getCount(anyString(), anyLong());
    }

}
