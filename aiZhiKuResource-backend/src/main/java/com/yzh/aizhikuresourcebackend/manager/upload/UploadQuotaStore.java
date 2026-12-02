package com.yzh.aizhikuresourcebackend.manager.upload;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 上传额度事务预占存储。
 *
 * <p>生产实现为 MySQL 行锁事务（{@link MySqlUploadQuotaStore}）；
 * 测试使用内存假实现模拟同样的原子语义。所有“检查 + 扣减”必须在
 * 同一事务/锁内完成，禁止先查后写。
 *
 * @author yzh
 * @since 2026/11/20
 */
public interface UploadQuotaStore {

    String STATUS_RESERVED = "RESERVED";
    String STATUS_SETTLED = "SETTLED";
    String STATUS_CLEANUP_PENDING = "CLEANUP_PENDING";
    String STATUS_RELEASED = "RELEASED";

    String DIM_USER_COUNT = "USER_COUNT";
    String DIM_SITE_BYTES = "SITE_BYTES";
    String DIM_SITE_COUNT = "SITE_COUNT";

    String SITE_SUBJECT = "SITE";
    String SITE_BYTES_TYPE = "all";

    /**
     * 按 userId + requestId 查询请求记录。
     */
    Optional<UploadRequestRecord> findRequest(long userId, String requestId);

    /**
     * 新建预占；若 userId + requestId 已存在则返回已有记录（created=false），
     * 额度不足抛 {@code UploadQuotaExceededException}。
     */
    UploadReserveOutcome reserve(UploadReserveCommand command);

    /**
     * 将 RELEASED 记录重新置为 RESERVED 并重新扣减额度（用于失败后重传）。
     */
    UploadReserveOutcome reacquire(long recordId, UploadReserveCommand command);

    /**
     * RESERVED → SETTLED 的条件更新；只有第一次生效。
     */
    boolean confirm(long recordId, long attempt, long actualBytes, Long resourceId);

    /**
     * RESERVED → RELEASED 的条件更新并退还额度；只有第一次生效。
     */
    boolean release(long recordId, long attempt, String reason);

    /** Atomically claims an expired attempt and refunds its reservation. */
    boolean expire(long recordId, long attempt, int staleSeconds);

    List<UploadRequestRecord> findPendingCleanup(int limit);

    void finishCleanup(long recordId, long attempt);

    void deferCleanup(long recordId, long attempt);

    /**
     * 记录已写入 COS 的对象 key（用于超时预占重试清理）。
     */
    boolean markObjectKey(long recordId, long attempt, String objectKey);

    /**
     * 查询超过指定时间仍停留在 RESERVED 的记录（超时预占对账）。
     *
     */
    List<UploadRequestRecord> findStaleReserved(int staleSeconds, int limit);

    /**
     * 查询日用量（次数维度）。
     */
    long usedCount(LocalDate usageDate, String dimension, String subject, String resourceType);

    /**
     * 查询日用量（字节维度）。
     */
    long usedBytes(LocalDate usageDate, String subject, String resourceType);
}
