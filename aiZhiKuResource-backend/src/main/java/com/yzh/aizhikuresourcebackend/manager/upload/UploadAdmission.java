package com.yzh.aizhikuresourcebackend.manager.upload;

import lombok.Getter;

import java.time.LocalDate;

/**
 * 一次上传/投稿操作的准入凭证。
 *
 * <p>由 {@code UploadQuotaService.begin()} 返回，随后传给业务 Service：
 * 成功落库时在同一事务内 confirm；明确失败时 release。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Getter
public final class UploadAdmission {

    private final Long recordId;

    private final String requestId;

    /** 已结算请求重试时返回的原资源 ID。 */
    private final Long existingResourceId;

    private final boolean completed;

    private final boolean noop;

    private final long reservedBytes;

    private final LocalDate usageDate;

    /** 超时预占恢复时，上一轮已写入的 COS key（上传前清理）。 */
    private final String previousObjectKey;

    private UploadAdmission(Long recordId, String requestId, Long existingResourceId, boolean completed,
                            boolean noop, long reservedBytes, LocalDate usageDate, String previousObjectKey) {
        this.recordId = recordId;
        this.requestId = requestId;
        this.existingResourceId = existingResourceId;
        this.completed = completed;
        this.noop = noop;
        this.reservedBytes = reservedBytes;
        this.usageDate = usageDate;
        this.previousObjectKey = previousObjectKey;
    }

    /**
     * 总开关关闭：跳过所有额度与幂等逻辑。
     */
    public static UploadAdmission noop() {
        return new UploadAdmission(null, null, null, false, true, 0L, null, null);
    }

    /**
     * 新建/恢复预占，可以继续上传。
     */
    public static UploadAdmission active(UploadRequestRecord record) {
        return new UploadAdmission(
                record.getId(),
                record.getRequestId(),
                null,
                false,
                false,
                record.getReservedBytes(),
                record.getUsageDate(),
                record.getObjectKey());
    }

    /**
     * 相同请求 ID 已成功落库：直接返回原资源，不得再次写 COS。
     */
    public static UploadAdmission completed(Long resourceId, String requestId) {
        return new UploadAdmission(null, requestId, resourceId, true, false, 0L, null, null);
    }

    public boolean isAlreadyCompleted() {
        return completed;
    }
}
