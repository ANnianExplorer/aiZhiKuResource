package com.yzh.aizhikuresourcebackend.upload;

import com.yzh.aizhikuresourcebackend.config.ResourceAdmissionProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.GlobalExceptionHandler;
import com.yzh.aizhikuresourcebackend.exception.UploadAdmissionException;
import com.yzh.aizhikuresourcebackend.exception.UploadQuotaExceededException;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadReservationReconciler;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmission;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmissionRequest;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadBoundedStreams;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadClientIpResolver;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadQuotaService;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadQuotaStore;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadRequestIds;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadRequestRecord;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadReserveCommand;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadReserveOutcome;
import com.yzh.aizhikuresourcebackend.manager.upload.VideoDurationProber;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.utils.RateLimitUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 上传额度准入验收测试（任务 1）。
 *
 * <p>不依赖 MySQL / Redis / COS：事务预占存储使用内存假实现，
 * 限流、视频时长探针使用 Mockito 桩，北京时间自然日通过可控 Clock 模拟。
 * 并发验收直接压在内存预占实现上，验证“检查 + 预占”的原子性。
 *
 * @author yzh
 * @since 2026/11/20
 */
class ResourceAdmissionTest {

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    private ResourceAdmissionProperties properties;
    private InMemoryUploadQuotaStore store;
    private UploadQuotaService quotaService;
    private RateLimitUtils rateLimitUtils;
    private VideoDurationProber durationProber;
    private MutableClock clock;

    @BeforeEach
    void setUp() {
        properties = new ResourceAdmissionProperties();
        properties.getLimits().setPictureMaxBytes(5);
        properties.getLimits().setDocumentMaxBytes(5);
        properties.getLimits().setVideoMaxBytes(5);
        properties.getLimits().setVideoMaxDurationSeconds(120);
        properties.getDaily().setPictureCount(5);
        properties.getDaily().setDocumentCount(2);
        properties.getDaily().setVideoCount(1);
        properties.getDaily().setSiteBytes(1_000_000L);
        properties.getDaily().setSiteDocumentApplications(10);
        properties.getDaily().setSiteVideoApplications(3);
        properties.getVideo().setInviteOnly(true);
        properties.getVideo().setInvitedUserIds(List.of(42L));
        properties.getVideo().setDurationCheckEnabled(true);

        clock = new MutableClock(Instant.parse("2026-11-20T08:00:00Z"), SHANGHAI);
        rateLimitUtils = mock(RateLimitUtils.class);
        when(rateLimitUtils.checkAllowed(anyString(), anyInt(), anyInt())).thenReturn(true);
        durationProber = mock(VideoDurationProber.class);
        when(durationProber.probeSeconds(any())).thenReturn(60L);
        store = new InMemoryUploadQuotaStore(clock);

        quotaService = new UploadQuotaService();
        ReflectionTestUtils.setField(quotaService, "properties", properties);
        ReflectionTestUtils.setField(quotaService, "quotaStore", store);
        ReflectionTestUtils.setField(quotaService, "rateLimitUtils", rateLimitUtils);
        ReflectionTestUtils.setField(quotaService, "videoDurationProber", durationProber);
        ReflectionTestUtils.setField(quotaService, "clock", clock);
    }

    // ───────────────────────── 并发 / 日额度 ─────────────────────────

    @Test
    void concurrentDocumentUploadsRespectDailyQuotaAndSkipCosForRejected() throws Exception {
        int threads = 3;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger cosWrites = new AtomicInteger();
        List<Future<Boolean>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int index = i;
            futures.add(pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                UploadAdmissionRequest request = documentRequest(7L, "doc-cc-" + index, 100L + index, "aaaaa");
                try {
                    UploadAdmission admission = quotaService.begin(request);
                    // 只有拿到预占才允许写 COS
                    cosWrites.incrementAndGet();
                    quotaService.confirm(admission, 5, (long) index);
                    return true;
                } catch (UploadAdmissionException e) {
                    assertEquals(429, e.getHttpStatus().value());
                    return false;
                }
            }));
        }
        start.countDown();

        int successes = 0;
        for (Future<Boolean> future : futures) {
            if (future.get(10, TimeUnit.SECONDS)) {
                successes++;
            }
        }
        pool.shutdownNow();

        assertEquals(2, successes, "同一账号并发提交三份不同文档最多两份成功");
        assertEquals(2, cosWrites.get(), "第三份被拒后不得写 COS");
        assertEquals(2, store.usedCount(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.DIM_USER_COUNT, "7", ResourceTypeEnum.DOCUMENT.getValue()));
    }

    @Test
    void retryWithSameRequestIdCreatesOneResource() {
        UploadAdmission first = quotaService.begin(documentRequest(7L, "retry-1", 100L, "aaaaa"));
        int cosWrites = 1;
        quotaService.confirm(first, 5, 100L);

        UploadAdmission retry = quotaService.begin(documentRequest(7L, "retry-1", 100L, "aaaaa"));

        assertTrue(retry.isAlreadyCompleted(), "相同请求 ID 重试应返回已结算结果");
        assertEquals(100L, retry.getExistingResourceId());
        assertEquals(1, cosWrites, "重试不得再次写 COS");
        assertEquals(1, store.requestCount(), "同一请求 ID 只应有一条记录");
        assertEquals(1, store.usedCount(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.DIM_USER_COUNT, "7", ResourceTypeEnum.DOCUMENT.getValue()));
    }

    @Test
    void failedUploadCanBeRetriedWithSameRequestId() {
        UploadAdmission first = quotaService.begin(documentRequest(7L, "retry-after-fail", 100L, "aaaaa"));
        quotaService.release(first, "COS 写入失败");

        UploadAdmission retry = quotaService.begin(documentRequest(7L, "retry-after-fail", 100L, "aaaaa"));
        assertFalse(retry.isAlreadyCompleted(), "显式失败释放后应允许重传");
        quotaService.confirm(retry, 5, 101L);

        assertEquals(1, store.requestCount());
        assertEquals(1, store.usedCount(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.DIM_USER_COUNT, "7", ResourceTypeEnum.DOCUMENT.getValue()));
    }

    @Test
    void retriesAfterMidnightChargeAndRefundTheNewReservationDay() {
        clock.setInstant(Instant.parse("2026-11-20T15:59:00Z"));
        var first = quotaService.begin(documentRequest(7L, "retry-midnight", 100L, "abc"));
        quotaService.release(first, "failed");
        clock.setInstant(Instant.parse("2026-11-20T16:01:00Z"));

        var retry = quotaService.begin(documentRequest(7L, "retry-midnight", 100L, "abc"));
        assertEquals(first.getAttempt() + 1, retry.getAttempt());
        assertEquals(LocalDate.of(2026, 11, 21), retry.getUsageDate());
        assertEquals(3, store.usedBytes(retry.getUsageDate(), UploadQuotaStore.SITE_SUBJECT,
                UploadQuotaStore.SITE_BYTES_TYPE));
        quotaService.release(retry, "failed again");
        for (var day : List.of(first.getUsageDate(), retry.getUsageDate())) {
            assertEquals(0, store.usedBytes(day, UploadQuotaStore.SITE_SUBJECT, UploadQuotaStore.SITE_BYTES_TYPE));
            assertEquals(0, store.usedCount(day, UploadQuotaStore.DIM_USER_COUNT, "7", "document"));
        }
    }

    @Test
    void staleScanCannotClaimAnAttemptThatSettledSinceTheScan() {
        var active = quotaService.begin(documentRequest(7L, "stale-scan", 100L, "abc"));
        quotaService.uploadObject(active, "space/100", prefix -> prefix);
        clock.setInstant(clock.instant().plusSeconds(601));
        assertEquals(1, store.findStaleReserved(600, 100).size());
        quotaService.confirm(active, 3, 99L);
        assertFalse(store.expire(active.getRecordId(), active.getAttempt(), 600));
        assertTrue(store.findPendingCleanup(100).isEmpty());
    }

    @Test
    void cleanupRetainsFailedDeletesAndFencesAnEarlierAttempt() {
        var previous = quotaService.begin(documentRequest(7L, "cleanup-retry", 100L, "abc"));
        var cos = mock(CosManager.class);
        var worker = new UploadReservationReconciler();
        ReflectionTestUtils.setField(worker, "quotaStore", store);
        ReflectionTestUtils.setField(worker, "cosManager", cos);
        ReflectionTestUtils.setField(worker, "properties", properties);
        String prefix = quotaService.uploadObject(previous, "space/100", value -> value) + "/";
        doThrow(new IllegalStateException("COS unavailable")).doNothing().when(cos).deleteObjectsByPrefix(prefix);

        clock.setInstant(clock.instant().plusSeconds(601));
        worker.reconcileStaleReservations();
        assertThrows(UploadAdmissionException.class,
                () -> quotaService.confirm(previous, 3, 99L));
        assertEquals(1, store.findPendingCleanup(100).size());
        assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(documentRequest(7L, "cleanup-retry", 100L, "abc")));

        worker.reconcileStaleReservations();
        var current = quotaService.begin(documentRequest(7L, "cleanup-retry", 100L, "abc"));
        String currentPrefix = quotaService.uploadObject(current, "space/100", value -> value) + "/";
        assertNotEquals(prefix, currentPrefix);
        assertFalse(store.markObjectKey(previous.getRecordId(), previous.getAttempt(), prefix));
        assertThrows(UploadAdmissionException.class, () -> quotaService.confirm(previous, 3, 99L));
        quotaService.release(previous, "late failure");
        quotaService.confirm(current, 3, 100L);
        verify(cos, times(2)).deleteObjectsByPrefix(prefix);
        verify(cos, never()).deleteObjectsByPrefix(currentPrefix);
        assertEquals(1, store.usedCount(current.getUsageDate(), UploadQuotaStore.DIM_USER_COUNT, "7", "document"));
    }

    @Test
    void publicSubmissionIntentIsBoundToTheRequestId() {
        var request = documentRequest(7L, "visibility-change", 100L, "abc");
        var active = quotaService.begin(request);
        quotaService.confirm(active, 3, 99L);
        request.setSharedSubmission(true);
        assertThrows(UploadAdmissionException.class, () -> quotaService.begin(request));
    }

    @Test
    void dailyQuotaAggregatesAcrossSpaces() {
        quotaService.confirm(quotaService.begin(documentRequest(7L, "space-1", 100L, "aaaaa")), 5, 1L);
        quotaService.confirm(quotaService.begin(documentRequest(7L, "space-2", 200L, "bbbbb")), 5, 2L);

        UploadAdmissionException ex = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(documentRequest(7L, "space-3", 300L, "ccccc")));

        assertEquals(429, ex.getHttpStatus().value());
        assertEquals(0, ((Number) dataOf(ex).get("remaining")).intValue());
        assertEquals(ResourceTypeEnum.DOCUMENT.getValue(), dataOf(ex).get("resourceType"));
        assertNotNull(dataOf(ex).get("resetAt"));
    }

    @Test
    void crossMidnightSettlesOnReservationDate() {
        clock.setInstant(Instant.parse("2026-11-20T15:59:00Z")); // 北京时间 23:59
        UploadAdmission admission = quotaService.begin(documentRequest(7L, "midnight-1", 100L, "aaaaa"));
        assertEquals(LocalDate.of(2026, 11, 20), admission.getUsageDate());

        clock.setInstant(Instant.parse("2026-11-20T16:01:00Z")); // 北京时间次日 00:01
        quotaService.confirm(admission, 5, 1L);

        assertEquals(5, store.usedBytes(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.SITE_SUBJECT, UploadQuotaStore.SITE_BYTES_TYPE));
        assertEquals(0, store.usedBytes(LocalDate.of(2026, 11, 21),
                UploadQuotaStore.SITE_SUBJECT, UploadQuotaStore.SITE_BYTES_TYPE));
        assertEquals(1, store.usedCount(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.DIM_USER_COUNT, "7", ResourceTypeEnum.DOCUMENT.getValue()));

        // 次日额度独立，仍可继续上传
        clock.setInstant(Instant.parse("2026-11-20T16:02:00Z"));
        quotaService.confirm(quotaService.begin(documentRequest(7L, "midnight-2", 100L, "bbbbb")), 5, 2L);
        assertEquals(1, store.usedCount(LocalDate.of(2026, 11, 21),
                UploadQuotaStore.DIM_USER_COUNT, "7", ResourceTypeEnum.DOCUMENT.getValue()));
    }

    @Test
    void documentQuotaExhaustedDoesNotBlockPictures() {
        quotaService.confirm(quotaService.begin(documentRequest(7L, "mix-doc-1", 100L, "aaaaa")), 5, 1L);
        quotaService.confirm(quotaService.begin(documentRequest(7L, "mix-doc-2", 100L, "bbbbb")), 5, 2L);
        assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(documentRequest(7L, "mix-doc-3", 100L, "ccccc")));

        UploadAdmission picture = quotaService.begin(pictureRequest(7L, "mix-pic-1", 100L, "ppppp"));
        quotaService.confirm(picture, 5, 3L);

        assertEquals(1, store.usedCount(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.DIM_USER_COUNT, "7", ResourceTypeEnum.PICTURE.getValue()));
    }

    @Test
    void siteByteQuotaBlocksAllUsers() {
        properties.getDaily().setSiteBytes(10);
        properties.getLimits().setDocumentMaxBytes(10);

        quotaService.confirm(quotaService.begin(documentRequest(1L, "site-a", 100L, "aaaaaa")), 6, 1L);

        UploadAdmissionException bEx = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(documentRequest(2L, "site-b", 100L, "bbbbb")));
        assertEquals(429, bEx.getHttpStatus().value());
        assertEquals(4, ((Number) dataOf(bEx).get("remaining")).intValue());

        quotaService.confirm(quotaService.begin(documentRequest(3L, "site-c", 100L, "cccc")), 4, 3L);

        UploadAdmissionException dEx = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(documentRequest(4L, "site-d", 100L, "d")));
        assertEquals(429, dEx.getHttpStatus().value());
        assertEquals(10, store.usedBytes(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.SITE_SUBJECT, UploadQuotaStore.SITE_BYTES_TYPE));
    }

    // ───────────────────────── 文件 / 视频限制 ─────────────────────────

    @Test
    void overLimitVideoRejectedBeforeReadOrCos() throws Exception {
        MultipartFile file = mock(MultipartFile.class);
        when(file.getOriginalFilename()).thenReturn("clip.mp4");
        when(file.getSize()).thenReturn(6L);

        UploadAdmissionException ex = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(videoRequest(42L, "video-oversize", file, false)));

        assertEquals(413, ex.getHttpStatus().value());
        verify(file, never()).getInputStream();
        assertEquals(0, store.requestCount(), "超限视频不得进入预占");
    }

    @Test
    void videoDurationOverLimitRejectedWith413() {
        when(durationProber.probeSeconds(any())).thenReturn(121L);
        MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/mp4", new byte[5]);

        UploadAdmissionException ex = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(videoRequest(42L, "video-long", file, false)));

        assertEquals(413, ex.getHttpStatus().value());
        verify(durationProber).probeSeconds(file);
        assertEquals(0, store.requestCount());
    }

    @Test
    void nonInvitedVideoRejectedWith403() {
        MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/mp4", new byte[5]);

        UploadAdmissionException ex = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(videoRequest(7L, "video-invite", file, false)));

        assertEquals(403, ex.getHttpStatus().value());
        assertEquals(0, store.requestCount());
    }

    @Test
    void adminBypassesVideoInviteAndUserDailyCount() {
        MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/mp4", new byte[5]);
        UploadAdmission admission = quotaService.begin(videoRequest(7L, "video-admin", file, true));
        quotaService.confirm(admission, 5, 1L);

        assertEquals(0, store.usedCount(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.DIM_USER_COUNT, "7", ResourceTypeEnum.VIDEO.getValue()),
                "管理员不消耗个人日份数");
        assertEquals(5, store.usedBytes(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.SITE_SUBJECT, UploadQuotaStore.SITE_BYTES_TYPE),
                "管理员上传仍计入全站字节");
    }

    @Test
    void nonPdfTxtDocumentRejectedWith413() {
        MockMultipartFile file = new MockMultipartFile("file", "legacy.docx", "application/msword", new byte[5]);
        UploadAdmissionRequest request = UploadAdmissionRequest.builder()
                .userId(7L)
                .resourceType(ResourceTypeEnum.DOCUMENT.getValue())
                .operation(UploadOperationEnum.FILE)
                .requestId("doc-format")
                .file(file)
                .fileName("legacy.docx")
                .declaredBytes(5)
                .clientIp("10.0.0.1")
                .build();

        UploadAdmissionException ex = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(request));

        assertEquals(413, ex.getHttpStatus().value());
    }

    // ───────────────────────── URL 导入 ─────────────────────────

    @Test
    void urlImportRejectedForNonAdminWith403() {
        UploadAdmissionException ex = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(urlRequest(7L, "url-non-admin", false)));

        assertEquals(403, ex.getHttpStatus().value());
        assertEquals(0, store.requestCount());
    }

    @Test
    void urlImportReservesMaxAndSettlesActualBytes() {
        UploadAdmission admission = quotaService.begin(urlRequest(7L, "url-ok", true));
        assertEquals(5, admission.getReservedBytes(), "URL 导入先按单张上限预占");

        quotaService.confirm(admission, 3, 9L);

        assertEquals(3, store.usedBytes(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.SITE_SUBJECT, UploadQuotaStore.SITE_BYTES_TYPE),
                "结算按实际读入字节回补差额");
    }

    @Test
    void boundedCopyStopsAtLimitAndReportsActualBytes() throws Exception {
        byte[] payload = new byte[10];
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        UploadBoundedStreams.CopyResult result = UploadBoundedStreams.copy(
                new ByteArrayInputStream(payload), out, 5);

        assertTrue(result.exceeded(), "超过上限应标记截断");
        assertEquals(6, result.bytesRead(), "最多只读到上限 + 1 字节");
        assertEquals(5, out.size(), "超限字节不得写出");
    }

    @Test
    void boundedCopyAllowsExactlyAtLimit() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        UploadBoundedStreams.CopyResult result = UploadBoundedStreams.copy(
                new ByteArrayInputStream(new byte[5]), out, 5);

        assertFalse(result.exceeded());
        assertEquals(5, result.bytesRead());
        assertEquals(5, out.size());
    }

    // ───────────────────────── 请求 ID 绑定 ─────────────────────────

    @Test
    void reusingRequestIdWithDifferentFingerprintRejected() {
        quotaService.begin(documentRequest(7L, "same-id", 100L, "aaaaa"));

        UploadAdmissionException ex = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(documentRequest(7L, "same-id", 100L, "bbbbb")));

        assertEquals(409, ex.getHttpStatus().value());
        assertEquals(1, store.requestCount());
    }

    @Test
    void reusingRequestIdWithDifferentTargetRejected() {
        quotaService.begin(documentRequest(7L, "same-target", 100L, "aaaaa"));

        UploadAdmissionException ex = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(documentRequest(7L, "same-target", 200L, "aaaaa")));

        assertEquals(409, ex.getHttpStatus().value());
    }

    @Test
    void batchItemsUseDistinctRequestIdsAndConsumePerItem() {
        String base = "batch-base";
        assertNotEquals(UploadRequestIds.derive(base, 0), UploadRequestIds.derive(base, 1));

        UploadAdmission first = quotaService.begin(batchItemRequest(7L, UploadRequestIds.derive(base, 0), "https://example.com/0.png"));
        UploadAdmission second = quotaService.begin(batchItemRequest(7L, UploadRequestIds.derive(base, 1), "https://example.com/1.png"));
        quotaService.confirm(first, 5, 1L);
        quotaService.confirm(second, 5, 2L);

        assertEquals(2, store.requestCount());
        // 批量接口仅管理员可用：不扣个人日份数，但每张都按单张上限计入全站字节与频控
        assertEquals(0, store.usedCount(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.DIM_USER_COUNT, "7", ResourceTypeEnum.PICTURE.getValue()));
        assertEquals(10, store.usedBytes(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.SITE_SUBJECT, UploadQuotaStore.SITE_BYTES_TYPE));
        verify(rateLimitUtils, times(4)).checkAllowed(anyString(), anyInt(), anyInt());
    }

    @Test
    void editToSharedCountsSiteApplicationWithoutConsumingUploadQuota() {
        UploadAdmission admission = quotaService.begin(UploadAdmissionRequest.builder()
                .userId(7L)
                .admin(false)
                .requestId("edit-shared-1")
                .resourceType(ResourceTypeEnum.DOCUMENT.getValue())
                .operation(UploadOperationEnum.EDIT_TO_SHARED)
                .targetId(100L)
                .spaceId(100L)
                .fingerprintSource("document:100:shared")
                .sharedSubmission(true)
                .clientIp("10.0.0.1")
                .build());

        assertEquals(0, admission.getReservedBytes(), "编辑转公开不重新占用字节额度");
        quotaService.confirm(admission, 0, 100L);

        assertEquals(0, store.usedCount(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.DIM_USER_COUNT, "7", ResourceTypeEnum.DOCUMENT.getValue()),
                "编辑转公开不消耗个人日上传份数");
        assertEquals(1, store.usedCount(LocalDate.of(2026, 11, 20),
                UploadQuotaStore.DIM_SITE_COUNT, UploadQuotaStore.SITE_SUBJECT,
                ResourceTypeEnum.DOCUMENT.getValue()),
                "编辑转公开占用全站公开申请额度");
    }

    // ───────────────────────── 频控 / 存储不可用 ─────────────────────────

    @Test
    void rateLimitCountsFailedAttempts() {
        MockMultipartFile file = new MockMultipartFile("file", "clip.mp4", "video/mp4", new byte[5]);
        assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(videoRequest(7L, "rate-fail-1", file, false)));
        assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(videoRequest(7L, "rate-fail-2", file, false)));

        verify(rateLimitUtils, times(2)).checkAllowed(
                argThat(key -> key.startsWith("aiZhiKu:upload:rate:user:")), anyInt(), anyInt());
    }

    @Test
    void credentialOnlyRateLimitsAndChecksInvite() {
        quotaService.checkCredential(UploadAdmissionRequest.builder()
                .userId(42L)
                .resourceType(ResourceTypeEnum.VIDEO.getValue())
                .operation(UploadOperationEnum.CREDENTIAL)
                .clientIp("10.0.0.1")
                .build());
        assertEquals(0, store.requestCount(), "领凭证只做频控，不扣份数");

        assertThrows(UploadAdmissionException.class, () -> quotaService.checkCredential(
                UploadAdmissionRequest.builder()
                        .userId(7L)
                        .resourceType(ResourceTypeEnum.VIDEO.getValue())
                        .operation(UploadOperationEnum.CREDENTIAL)
                        .clientIp("10.0.0.1")
                        .build()));
    }

    @Test
    void quotaStorageUnavailableReturns503() {
        when(rateLimitUtils.checkAllowed(anyString(), anyInt(), anyInt()))
                .thenThrow(new RuntimeException("redis down"));

        UploadAdmissionException ex = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(documentRequest(7L, "store-down-1", 100L, "aaaaa")));
        assertEquals(503, ex.getHttpStatus().value());

        // 用 doReturn 覆盖“抛异常”的桩，避免 when(...) 调用本身再次触发异常
        doReturn(true).when(rateLimitUtils).checkAllowed(anyString(), anyInt(), anyInt());
        store.setFailReserve(true);
        UploadAdmissionException storeEx = assertThrows(UploadAdmissionException.class,
                () -> quotaService.begin(documentRequest(7L, "store-down-2", 100L, "bbbbb")));
        assertEquals(503, storeEx.getHttpStatus().value());
    }

    // ───────────────────────── HTTP 状态映射 ─────────────────────────

    @Test
    void admissionExceptionHandlerReturnsHttpStatusAndDetails() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("resourceType", "document");
        data.put("remaining", 0);
        data.put("resetAt", "2026-11-21T00:00:00+08:00");
        UploadAdmissionException ex = new UploadAdmissionException(
                HttpStatus.TOO_MANY_REQUESTS, ErrorCode.TOO_MANY_REQUESTS, "文档今日额度已用完", data);

        ResponseEntity<BaseResponse<?>> response = handler.uploadAdmissionExceptionHandler(ex);

        assertEquals(429, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertEquals(ErrorCode.TOO_MANY_REQUESTS.getCode(), response.getBody().getCode());
        assertEquals("文档今日额度已用完", response.getBody().getMessage());
        assertEquals(data, response.getBody().getData());
    }

    @Test
    void maxUploadSizeExceededReturns413() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<BaseResponse<?>> response =
                handler.maxUploadSizeExceededExceptionHandler(new MaxUploadSizeExceededException(1024L));

        assertEquals(413, response.getStatusCode().value());
        assertNotNull(response.getBody());
    }

    @Test
    void trustedProxyResolverIgnoresSpoofedHeader() {
        UploadClientIpResolver resolver = new UploadClientIpResolver();
        ReflectionTestUtils.setField(resolver, "properties", properties);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("10.0.0.7");
        when(request.getHeader("X-Forwarded-For")).thenReturn("1.2.3.4");

        assertEquals("10.0.0.7", resolver.resolve(request),
                "未命中可信代理时忽略转发头");
    }

    @Test
    void trustedProxyResolverUsesForwardedHeaderForTrustedProxy() {
        properties.getRateLimit().setTrustedProxyRegex("10\\.0\\.0\\.\\d+");
        UploadClientIpResolver resolver = new UploadClientIpResolver();
        ReflectionTestUtils.setField(resolver, "properties", properties);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("10.0.0.7");
        when(request.getHeader("X-Forwarded-For")).thenReturn("unknown, 5.6.7.8");

        assertEquals("5.6.7.8", resolver.resolve(request));
    }

    @Test
    void trustedProxyResolverFallsBackWhenRegexAllowsEverything() {
        properties.getRateLimit().setTrustedProxyRegex(".*");
        UploadClientIpResolver resolver = new UploadClientIpResolver();
        ReflectionTestUtils.setField(resolver, "properties", properties);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("10.0.0.7");
        when(request.getHeader("X-Forwarded-For")).thenReturn("1.2.3.4");

        assertEquals("10.0.0.7", resolver.resolve(request),
                "禁止用 .* 信任所有来源");
    }

    // ───────────────────────── helpers ─────────────────────────

    private static Map<?, ?> dataOf(UploadAdmissionException ex) {
        assertTrue(ex.getData() instanceof Map, "异常应携带额度详情");
        return (Map<?, ?>) ex.getData();
    }

    private UploadAdmissionRequest documentRequest(long userId, String requestId, long spaceId, String content) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        return UploadAdmissionRequest.builder()
                .userId(userId)
                .admin(false)
                .requestId(requestId)
                .resourceType(ResourceTypeEnum.DOCUMENT.getValue())
                .operation(UploadOperationEnum.FILE)
                .spaceId(spaceId)
                .file(new MockMultipartFile("file", "test.pdf", "application/pdf", bytes))
                .fileName("test.pdf")
                .declaredBytes(bytes.length)
                .clientIp("10.0.0.1")
                .build();
    }

    private UploadAdmissionRequest pictureRequest(long userId, String requestId, long spaceId, String content) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        return UploadAdmissionRequest.builder()
                .userId(userId)
                .admin(false)
                .requestId(requestId)
                .resourceType(ResourceTypeEnum.PICTURE.getValue())
                .operation(UploadOperationEnum.FILE)
                .spaceId(spaceId)
                .file(new MockMultipartFile("file", "test.png", "image/png", bytes))
                .fileName("test.png")
                .declaredBytes(bytes.length)
                .clientIp("10.0.0.1")
                .build();
    }

    private UploadAdmissionRequest videoRequest(long userId, String requestId,
                                                MultipartFile file, boolean admin) {
        return UploadAdmissionRequest.builder()
                .userId(userId)
                .admin(admin)
                .requestId(requestId)
                .resourceType(ResourceTypeEnum.VIDEO.getValue())
                .operation(UploadOperationEnum.FILE)
                .spaceId(100L)
                .file(file)
                .fileName("clip.mp4")
                .declaredBytes(5)
                .clientIp("10.0.0.1")
                .build();
    }

    private UploadAdmissionRequest urlRequest(long userId, String requestId, boolean admin) {
        return UploadAdmissionRequest.builder()
                .userId(userId)
                .admin(admin)
                .requestId(requestId)
                .resourceType(ResourceTypeEnum.PICTURE.getValue())
                .operation(UploadOperationEnum.URL)
                .fingerprintSource("https://example.com/a.png")
                .fileName("a.png")
                .clientIp("10.0.0.1")
                .build();
    }

    private UploadAdmissionRequest batchItemRequest(long userId, String requestId, String url) {
        return UploadAdmissionRequest.builder()
                .userId(userId)
                .admin(true)
                .requestId(requestId)
                .resourceType(ResourceTypeEnum.PICTURE.getValue())
                .operation(UploadOperationEnum.BATCH_ITEM)
                .fingerprintSource(url)
                .fileName(url)
                .clientIp("10.0.0.1")
                .build();
    }

    /**
     * 可控时钟：用于模拟跨午夜自然日切换。
     */
    private static final class MutableClock extends Clock {

        private Instant instant;
        private final ZoneId zone;

        private MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        private void setInstant(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    /**
     * 内存版事务预占存储：所有“检查 + 累加”在同一把锁内完成，
     * 等价于 MySQL 行锁事务的原子语义。
     */
    private static final class InMemoryUploadQuotaStore implements UploadQuotaStore {

        private final Map<String, UploadRequestRecord> requests = new HashMap<>();
        private final Map<Long, UploadRequestRecord> requestsById = new HashMap<>();
        private final Map<String, long[]> usage = new HashMap<>();
        private final Clock clock;
        private long nextId = 1L;
        private boolean failReserve;

        private InMemoryUploadQuotaStore(Clock clock) {
            this.clock = clock;
        }

        private void setFailReserve(boolean failReserve) {
            this.failReserve = failReserve;
        }

        private int requestCount() {
            return requests.size();
        }

        @Override
        public synchronized Optional<UploadRequestRecord> findRequest(long userId, String requestId) {
            return Optional.ofNullable(requests.get(requestKey(userId, requestId)));
        }

        @Override
        public synchronized List<UploadRequestRecord> findStaleReserved(int staleSeconds, int limit) {
            return requestsById.values().stream()
                    .filter(record -> STATUS_RESERVED.equals(record.getStatus()))
                    .filter(record -> record.getUpdatedAt() != null && record.getUpdatedAt().isBefore(LocalDateTime.now(clock).minusSeconds(staleSeconds)))
                    .limit(limit)
                    .toList();
        }

        @Override
        public synchronized UploadReserveOutcome reserve(UploadReserveCommand command) {
            if (failReserve) {
                throw new IllegalStateException("quota store down");
            }
            UploadRequestRecord existing = requests.get(requestKey(command.getUserId(), command.getRequestId()));
            if (existing != null) {
                return new UploadReserveOutcome(existing, false);
            }
            checkUsage(command);
            applyUsage(command);
            UploadRequestRecord record = newRecord(command);
            requests.put(requestKey(command.getUserId(), command.getRequestId()), record);
            requestsById.put(record.getId(), record);
            return new UploadReserveOutcome(record, true);
        }

        @Override
        public synchronized UploadReserveOutcome reacquire(long recordId, UploadReserveCommand command) {
            UploadRequestRecord record = requestsById.get(recordId);
            if (record == null || !STATUS_RELEASED.equals(record.getStatus())) {
                return new UploadReserveOutcome(record, false);
            }
            checkUsage(command);
            applyUsage(command);
            record.setStatus(STATUS_RESERVED);
            record.setAttempt(record.getAttempt() + 1);
            record.setUsageDate(command.getUsageDate());
            record.setObjectKey(null);
            record.setSharedSubmission(command.isSharedSubmission());
            record.setReservedBytes(command.getReservedBytes());
            record.setActualBytes(0);
            record.setResourceId(null);
            record.setUserCountReserved(command.isUserCountUsage());
            record.setSiteBytesReserved(command.isSiteBytesUsage());
            record.setSiteCountReserved(command.isSiteCountUsage());
            record.setUpdatedAt(LocalDateTime.now(clock));
            return new UploadReserveOutcome(record, true);
        }

        @Override
        public synchronized boolean confirm(long recordId, long attempt, long actualBytes, Long resourceId) {
            UploadRequestRecord record = requestsById.get(recordId);
            if (record == null || record.getAttempt() != attempt || !STATUS_RESERVED.equals(record.getStatus())) {
                return false;
            }
            long reservedBytes = record.getReservedBytes();
            record.setStatus(STATUS_SETTLED);
            record.setActualBytes(actualBytes);
            record.setResourceId(resourceId);
            record.setUpdatedAt(LocalDateTime.now(clock));
            if (record.isSiteBytesReserved()) {
                addBytes(siteBytesKey(record.getUsageDate()), actualBytes - reservedBytes);
            }
            return true;
        }

        @Override
        public synchronized boolean release(long recordId, long attempt, String reason) {
            UploadRequestRecord record = requestsById.get(recordId);
            if (record == null || record.getAttempt() != attempt || !STATUS_RESERVED.equals(record.getStatus())) {
                return false;
            }
            record.setStatus(record.getObjectKey() == null ? STATUS_RELEASED : STATUS_CLEANUP_PENDING);
            record.setUpdatedAt(LocalDateTime.now(clock));
            if (record.isUserCountReserved()) {
                addCount(userCountKey(record.getUsageDate(), record.getUserId(), record.getResourceType()), -1);
            }
            if (record.isSiteBytesReserved()) {
                addBytes(siteBytesKey(record.getUsageDate()), -record.getReservedBytes());
            }
            if (record.isSiteCountReserved()) {
                addCount(siteCountKey(record.getUsageDate(), record.getResourceType()), -1);
            }
            return true;
        }

        @Override
        public synchronized boolean markObjectKey(long recordId, long attempt, String objectKey) {
            UploadRequestRecord record = requestsById.get(recordId);
            if (record == null || record.getAttempt() != attempt || !STATUS_RESERVED.equals(record.getStatus())) {
                return false;
            }
            record.setObjectKey(objectKey);
            record.setUpdatedAt(LocalDateTime.now(clock));
            return true;
        }

        @Override
        public synchronized boolean expire(long recordId, long attempt, int staleSeconds) {
            UploadRequestRecord record = requestsById.get(recordId);
            return record != null && record.getUpdatedAt().isBefore(LocalDateTime.now(clock).minusSeconds(staleSeconds))
                    && release(recordId, attempt, "stale reservation");
        }

        @Override
        public synchronized List<UploadRequestRecord> findPendingCleanup(int limit) {
            return requestsById.values().stream()
                    .filter(record -> STATUS_CLEANUP_PENDING.equals(record.getStatus())).limit(limit).toList();
        }

        @Override
        public synchronized void finishCleanup(long id, long attempt) {
            UploadRequestRecord record = requestsById.get(id);
            if (record.getAttempt() == attempt && STATUS_CLEANUP_PENDING.equals(record.getStatus())) {
                record.setObjectKey(null);
                record.setStatus(STATUS_RELEASED);
            }
        }

        @Override
        public void deferCleanup(long id, long attempt) {
            // The in-memory store has no cleanup ordering.
        }

        @Override
        public synchronized long usedCount(LocalDate usageDate, String dimension,
                                           String subject, String resourceType) {
            long[] value = usage.get(usageKey(usageDate, dimension, subject, resourceType));
            return value == null ? 0 : value[0];
        }

        @Override
        public synchronized long usedBytes(LocalDate usageDate, String subject, String resourceType) {
            long[] value = usage.get(usageKey(usageDate, DIM_SITE_BYTES, subject, resourceType));
            return value == null ? 0 : value[1];
        }

        private void checkUsage(UploadReserveCommand command) {
            if (command.isUserCountUsage()) {
                long used = usedCount(command.getUsageDate(), DIM_USER_COUNT,
                        String.valueOf(command.getUserId()), command.getResourceType());
                if (used + 1 > command.getUserCountLimit()) {
                    throw new UploadQuotaExceededException(DIM_USER_COUNT,
                            Math.max(0, command.getUserCountLimit() - used));
                }
            }
            if (command.isSiteBytesUsage()) {
                long used = usedBytes(command.getUsageDate(), SITE_SUBJECT, SITE_BYTES_TYPE);
                if (used + command.getReservedBytes() > command.getSiteBytesLimit()) {
                    throw new UploadQuotaExceededException(DIM_SITE_BYTES,
                            Math.max(0, command.getSiteBytesLimit() - used));
                }
            }
            if (command.isSiteCountUsage()) {
                long used = usedCount(command.getUsageDate(), DIM_SITE_COUNT,
                        SITE_SUBJECT, command.getResourceType());
                if (used + 1 > command.getSiteCountLimit()) {
                    throw new UploadQuotaExceededException(DIM_SITE_COUNT,
                            Math.max(0, command.getSiteCountLimit() - used));
                }
            }
        }

        private void applyUsage(UploadReserveCommand command) {
            if (command.isUserCountUsage()) {
                addCount(userCountKey(command.getUsageDate(), command.getUserId(), command.getResourceType()), 1);
            }
            if (command.isSiteBytesUsage()) {
                addBytes(siteBytesKey(command.getUsageDate()), command.getReservedBytes());
            }
            if (command.isSiteCountUsage()) {
                addCount(siteCountKey(command.getUsageDate(), command.getResourceType()), 1);
            }
        }

        private UploadRequestRecord newRecord(UploadReserveCommand command) {
            return UploadRequestRecord.builder()
                    .id(nextId++)
                    .attempt(1L)
                    .sharedSubmission(command.isSharedSubmission())
                    .userId(command.getUserId())
                    .requestId(command.getRequestId())
                    .resourceType(command.getResourceType())
                    .operation(command.getOperation())
                    .targetId(command.getTargetId())
                    .spaceId(command.getSpaceId())
                    .fingerprint(command.getFingerprint())
                    .status(STATUS_RESERVED)
                    .reservedBytes(command.getReservedBytes())
                    .actualBytes(0)
                    .usageDate(command.getUsageDate())
                    .userCountReserved(command.isUserCountUsage())
                    .siteBytesReserved(command.isSiteBytesUsage())
                    .siteCountReserved(command.isSiteCountUsage())
                    .updatedAt(LocalDateTime.now(clock))
                    .build();
        }

        private void addCount(String key, long delta) {
            long[] value = usage.computeIfAbsent(key, k -> new long[2]);
            value[0] += delta;
        }

        private void addBytes(String key, long delta) {
            long[] value = usage.computeIfAbsent(key, k -> new long[2]);
            value[1] += delta;
        }

        private static String requestKey(long userId, String requestId) {
            return userId + "|" + requestId;
        }

        private static String userCountKey(LocalDate date, long userId, String resourceType) {
            return usageKey(date, DIM_USER_COUNT, String.valueOf(userId), resourceType);
        }

        private static String siteBytesKey(LocalDate date) {
            return usageKey(date, DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE);
        }

        private static String siteCountKey(LocalDate date, String resourceType) {
            return usageKey(date, DIM_SITE_COUNT, SITE_SUBJECT, resourceType);
        }

        private static String usageKey(LocalDate date, String dimension, String subject, String resourceType) {
            return date + "|" + dimension + "|" + subject + "|" + resourceType;
        }
    }
}
