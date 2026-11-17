package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheStore;
import com.yzh.aizhikuresourcebackend.service.LikeCountService;
import com.yzh.aizhikuresourcebackend.service.like.LikePostCommitMaintainer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 提交后维护器契约：HTTP 与 MQ 共用同一套缓存/计数规则。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikePostCommitMaintainerTest {

    private static final String REQUEST_ID = "b7805c07-ed68-4b1f-a2ca-e04652d0009f";

    private LikeCacheStore cacheStore;
    private LikeCountService countService;
    private CommonCacheManager commonCacheManager;
    private LikeProperties properties;
    private LikePostCommitMaintainer maintainer;

    @BeforeEach
    void setUp() {
        cacheStore = mock(LikeCacheStore.class);
        countService = mock(LikeCountService.class);
        commonCacheManager = mock(CommonCacheManager.class);
        properties = new LikeProperties();
        properties.getCount().setEnabled(true);

        maintainer = new LikePostCommitMaintainer();
        ReflectionTestUtils.setField(maintainer, "cacheStore", cacheStore);
        ReflectionTestUtils.setField(maintainer, "likeCountService", countService);
        ReflectionTestUtils.setField(maintainer, "properties", properties);
        ReflectionTestUtils.setField(maintainer, "commonCacheManager", commonCacheManager);
    }

    @Test
    void mysqlChanged_invalidatesBaseAndBackfillsState() {
        maintainer.maintain(command(true), LikeWriteMode.MYSQL, applied(true, true));

        verify(cacheStore).deleteCount("picture", 20001L);
        verify(cacheStore).putState(10L, "picture", 20001L, 1L, true);
        verify(countService).deleteBase("picture", 20001L);
        verify(countService, never()).addDelta(anyString(), eq(20001L), eq(1));
        // 旧管理端总量与 recent7 快照都必须失效。
        verify(commonCacheManager).invalidate(eq(CommonCacheManager.CACHE_RESOURCE_LIKE_COUNT),
                eq("picture:20001"), eq(CommonCacheManager.CacheLevel.DISTRIBUTED));
        verify(commonCacheManager).invalidate(eq(CommonCacheManager.CACHE_RESOURCE_LIKE_COUNT),
                eq("picture:20001:recent7"), eq(CommonCacheManager.CacheLevel.DISTRIBUTED));
    }

    @Test
    void redisChanged_appendsPositiveDelta() {
        maintainer.maintain(command(true), LikeWriteMode.REDIS, applied(true, true));

        // Redis 模式事务内不写 DB 计数，提交后只追加 delta。
        verify(countService).addDelta("picture", 20001L, 1);
        verify(countService, never()).deleteBase(anyString(), eq(20001L));
    }

    @Test
    void redisUnlike_appendsNegativeDelta() {
        maintainer.maintain(command(false), LikeWriteMode.REDIS,
                new LikeCommandResultVO(REQUEST_ID, LikeCommandStatusEnum.APPLIED,
                        "2", false, true));

        verify(countService).addDelta("picture", 20001L, -1);
    }

    @Test
    void mqChanged_appendsDeltaLikeRedis() {
        maintainer.maintain(command(true), LikeWriteMode.MQ, applied(true, true));

        // MQ 消费与 Redis 模式共用“事务后 delta”，不能走 deleteBase。
        verify(countService).addDelta("picture", 20001L, 1);
        verify(countService, never()).deleteBase(anyString(), eq(20001L));
    }

    @Test
    void mqCountDisabled_deletesBaseInsteadOfDelta() {
        properties.getCount().setEnabled(false);

        maintainer.maintain(command(true), LikeWriteMode.MQ, applied(true, true));

        // 回退开关关闭实时计数：消费者事务内写了 DB 计数，这里只失效 base。
        verify(countService).deleteBase("picture", 20001L);
        verify(countService, never()).addDelta(anyString(), eq(20001L), eq(1));
    }

    @Test
    void replayChangedFalse_doesNotTouchCounts() {
        maintainer.maintain(command(true), LikeWriteMode.MQ, applied(true, false));

        // 重放仍可回填状态缓存，但绝不能再次追加 delta 或失效计数。
        verify(cacheStore).putState(10L, "picture", 20001L, 1L, true);
        verify(cacheStore, never()).deleteCount(anyString(), eq(20001L));
        verify(countService, never()).addDelta(anyString(), eq(20001L), eq(1));
        verify(countService, never()).deleteBase(anyString(), eq(20001L));
    }

    @Test
    void conflict_backfillsStateWithoutCountChanges() {
        maintainer.maintain(command(true), LikeWriteMode.MYSQL,
                new LikeCommandResultVO(REQUEST_ID, LikeCommandStatusEnum.CONFLICT,
                        "5", false, false));

        verify(cacheStore).putState(10L, "picture", 20001L, 5L, false);
        verify(cacheStore, never()).deleteCount(anyString(), eq(20001L));
        verify(countService, never()).addDelta(anyString(), eq(20001L), eq(1));
        verify(countService, never()).deleteBase(anyString(), eq(20001L));
    }

    @Test
    void cacheFailure_isSwallowed() {
        doThrow(new RuntimeException("redis down"))
                .when(cacheStore).deleteCount("picture", 20001L);

        // 缓存是旁路：异常不能反向影响已经提交的命令。
        assertDoesNotThrow(() -> maintainer.maintain(
                command(true), LikeWriteMode.MYSQL, applied(true, true)));
    }

    /**
     * 构造测试命令。
     *
     * @param liked 目标状态
     * @return 命令
     */
    private static LikeCommand command(boolean liked) {
        return new LikeCommand(1, REQUEST_ID, "10", "picture", "20001", liked, "0");
    }

    /**
     * 构造 APPLIED 结果。
     *
     * @param liked   生效后的状态
     * @param changed 本次是否改变关系
     * @return 结果
     */
    private static LikeCommandResultVO applied(boolean liked, boolean changed) {
        return new LikeCommandResultVO(REQUEST_ID, LikeCommandStatusEnum.APPLIED,
                "1", liked, changed);
    }
}
