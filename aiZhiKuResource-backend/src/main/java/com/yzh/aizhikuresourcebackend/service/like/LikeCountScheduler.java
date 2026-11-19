package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountReconcileVO;
import com.yzh.aizhikuresourcebackend.mapper.LikeCommandReceiptMapper;
import com.yzh.aizhikuresourcebackend.service.LikeCountService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/**
 * 计数维护任务：批量应用 countPending / 旧 Redis 排水 + 对账。
 *
 * <p>两个任务共用分布式锁 key {@code aiZhiKu:like:count:maintenance}：
 * 多实例部署时同一时刻只有一个实例执行；排水和对账也不会互相穿插。
 * Phase B1 的批量模式直接调用 {@link LikeCountBatchApplier}，不再使用旧
 * Redis WAL 排水；旧对账在批量模式下禁用，避免和 pending 叠加。
 *
 * <p>手动入口 {@link #reconcileNow()} 也走同一个锁切面；抢不到锁时切面返回
 * null，Controller 转成 BUSY 报告，不阻塞 HTTP 线程。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
@Slf4j
public class LikeCountScheduler {

    /** 排水与对账共用的维护锁。 */
    private static final String MAINTENANCE_LOCK = "aiZhiKu:like:count:maintenance";

    /** 终态回执清理锁；与计数排水解耦，避免大表删除阻塞 worker。 */
    private static final String RECEIPT_CLEANUP_LOCK = "aiZhiKu:like:receipt:cleanup";

    @Resource
    private LikeCountService likeCountService;

    @Resource
    private LikeCountBatchApplier batchApplier;

    @Resource
    private LikeCommandReceiptMapper receiptMapper;

    @Resource
    private LikeProperties properties;

    /**
     * 定时排水：默认 10 秒一轮，首次延迟 15 秒避开应用启动。
     */
    @Scheduled(fixedDelayString = "${like.count.drain-interval-ms:10000}",
            initialDelayString = "${like.count.drain-initial-delay-ms:15000}")
    @DistributedScheduledLock(key = MAINTENANCE_LOCK, leaseSeconds = 120)
    public void drainScheduled() {
        try {
            if (properties.getCount().isBatchEnabled()) {
                if (!properties.getCount().isDrainEnabled()) {
                    return;
                }
                int applied = applyPendingBatches();
                if (applied > 0) {
                    log.info("批量计数应用完成: applied={}", applied);
                }
            } else {
                likeCountService.drainOnce();
            }
        } catch (Exception e) {
            // 排水失败保留 WAL/待计数回执，下一轮重放；异常不能打爆调度线程。
            log.error("点赞计数定时排水失败", e);
        }
    }

    /**
     * 手动触发一轮排水；批量模式返回是否已无待计数回执。
     *
     * @return true=本轮结束且无遗留；false=失败/积压
     */
    @DistributedScheduledLock(key = MAINTENANCE_LOCK, leaseSeconds = 120)
    public boolean drainNow() {
        if (properties.getCount().isBatchEnabled()) {
            if (!properties.getCount().isDrainEnabled()) {
                return true;
            }
            applyPendingBatches();
            return receiptMapper.countPendingAll() == 0;
        }
        return likeCountService.drainOnce();
    }

    /**
     * 批量模式按 drainMaxBatches 连续领取；单批不足即认为队列已清空。
     *
     * @return 本轮应用的回执数
     */
    private int applyPendingBatches() {
        LikeProperties.Count cfg = properties.getCount();
        int batchSize = Math.max(1, cfg.getDrainBatchSize());
        int maxBatches = Math.max(1, cfg.getDrainMaxBatches());
        int total = 0;
        for (int i = 0; i < maxBatches; i++) {
            int applied = batchApplier.applyPendingBatch(batchSize);
            total += applied;
            if (applied < batchSize) {
                break;
            }
        }
        return total;
    }

    /**
     * 定期清理过期终态回执。
     *
     * <p>保留期覆盖前端 pending、服务端受理超期、Broker 重试/DLQ 与人工补投窗口；
     * 只删除 countPending=0 的终态行，待计数/受理中行永不删除。
     */
    @Scheduled(fixedDelayString = "${like.receipt.cleanup-interval-ms:86400000}",
            initialDelayString = "${like.receipt.cleanup-initial-delay-ms:300000}")
    @DistributedScheduledLock(key = RECEIPT_CLEANUP_LOCK, leaseSeconds = 300)
    public void cleanupReceiptsScheduled() {
        if (!properties.getCount().isBatchEnabled()) {
            // B1 迁移前没有 countPending 列；批量模式开启后才执行清理。
            return;
        }
        LikeProperties.Receipt cfg = properties.getReceipt();
        Date before = Date.from(Instant.now().minus(Math.max(1, cfg.getRetentionDays()),
                ChronoUnit.DAYS));
        int batchSize = Math.max(1, cfg.getCleanupBatchSize());
        int maxBatches = Math.max(1, cfg.getCleanupMaxBatches());
        int total = 0;
        try {
            for (int i = 0; i < maxBatches; i++) {
                int deleted = receiptMapper.deleteTerminalBefore(before, batchSize);
                total += deleted;
                if (deleted < batchSize) {
                    break;
                }
            }
            if (total > 0) {
                log.info("清理过期点赞回执完成: deleted={}, before={}", total, before);
            }
        } catch (Exception e) {
            log.error("清理过期点赞回执失败: before={}", before, e);
        }
    }

    /**
     * 定时全量对账：默认每小时一次，首次延迟 5 分钟。
     */
    @Scheduled(fixedDelayString = "${like.count.reconcile-interval-ms:3600000}",
            initialDelayString = "${like.count.reconcile-initial-delay-ms:300000}")
    @DistributedScheduledLock(key = MAINTENANCE_LOCK, leaseSeconds = 300)
    public void reconcileScheduled() {
        if (properties.getCount().isBatchEnabled()) {
            // 旧对账会读检查点绝对值覆盖，和 countPending 叠加会重复计数；B2 前禁用。
            log.info("批量计数模式跳过旧 Redis 对账");
            return;
        }
        try {
            LikeCountReconcileVO report = likeCountService.reconcile();
            log.info("点赞计数定时对账完成: status={} scanned={} mismatched={} updated={}",
                    report.getStatus(), report.getScanned(), report.getMismatched(),
                    report.getUpdated());
        } catch (Exception e) {
            log.error("点赞计数定时对账失败", e);
        }
    }

    /**
     * 手动全量对账。
     *
     * @return 对账报告；锁被占用时返回 null（由切面直接返回）
     */
    @DistributedScheduledLock(key = MAINTENANCE_LOCK, leaseSeconds = 300)
    public LikeCountReconcileVO reconcileNow() {
        if (properties.getCount().isBatchEnabled()) {
            return LikeCountReconcileVO.disabled();
        }
        return likeCountService.reconcile();
    }
}
