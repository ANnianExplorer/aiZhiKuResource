package com.yzh.aizhikuresourcebackend.exception;

import lombok.Getter;

/**
 * 事务预占失败（内部异常）：由 {@code UploadQuotaStore} 在原子扣减
 * 未命中时抛出，再由 {@code UploadQuotaService} 映射为 HTTP 429。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Getter
public class UploadQuotaExceededException extends RuntimeException {

    /** 触顶维度：USER_COUNT / SITE_BYTES / SITE_COUNT。 */
    private final String dimension;

    /** 剩余额度（份数或字节）。 */
    private final long remaining;

    public UploadQuotaExceededException(String dimension, long remaining) {
        super("upload quota exceeded: " + dimension + ", remaining=" + remaining);
        this.dimension = dimension;
        this.remaining = remaining;
    }
}
