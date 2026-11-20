package com.yzh.aizhikuresourcebackend.manager.upload;

import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.config.ResourceAdmissionProperties;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * 超时上传预占对账。
 *
 * <p>结算（resource_admission_request → SETTLED）与资源落库在同一数据库事务内完成，
 * 因此一条记录长时间停留在 RESERVED 只可能是业务事务未提交/进程中断：
 * 此时对账可以安全地释放预占并删除已写入的孤儿 COS 对象。
 *
 * <p>多实例安全由 {@link DistributedScheduledLock} 保证；重复对账无害
 * （release / 删除都是条件操作）。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Component
@Slf4j
public class UploadReservationReconciler {

    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    /** 单轮最多处理的记录数，避免一次扫描过大。 */
    private static final int BATCH_SIZE = 100;

    @Resource
    private UploadQuotaStore quotaStore;

    @Resource
    private CosManager cosManager;

    @Resource
    private ResourceAdmissionProperties properties;

    /**
     * 每 5 分钟清理一轮超时预占；首次延迟 1 分钟，避开应用启动。
     */
    @Scheduled(fixedDelay = 300_000L, initialDelay = 60_000L)
    @DistributedScheduledLock(key = "upload:staleReservation", leaseSeconds = 300)
    public void reconcileStaleReservations() {
        LocalDateTime before = LocalDateTime.now(SHANGHAI)
                .minusSeconds(properties.getStaleReservationSeconds());
        List<UploadRequestRecord> stale = quotaStore.findStaleReserved(before, BATCH_SIZE);
        if (stale.isEmpty()) {
            return;
        }
        int released = 0;
        for (UploadRequestRecord record : stale) {
            try {
                if (StringUtils.hasText(record.getObjectKey())) {
                    cosManager.deleteObjectQuietly(record.getObjectKey());
                }
                if (quotaStore.release(record.getId(), "stale reservation")) {
                    released++;
                }
            } catch (RuntimeException e) {
                // 单条失败不阻断整轮，下一轮继续对账
                log.warn("清理超时上传预占失败 recordId={}", record.getId(), e);
            }
        }
        log.info("超时上传预占清理完成: scanned={}, released={}", stale.size(), released);
    }
}
