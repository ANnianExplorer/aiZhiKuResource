package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountReconcileVO;
import com.yzh.aizhikuresourcebackend.service.LikeCountService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Stage 3 计数维护任务：排水 + 全量对账。
 *
 * <p>两个任务共用分布式锁 key {@code aiZhiKu:like:count:maintenance}：
 * 多实例部署时同一时刻只有一个实例执行；排水和对账也不会互相穿插，
 * 避免“对账绝对值覆盖”和“WAL 重放增量”叠加。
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

    @Resource
    private LikeCountService likeCountService;

    /**
     * 定时排水：默认 10 秒一轮，首次延迟 15 秒避开应用启动。
     */
    @Scheduled(fixedDelayString = "${like.count.drain-interval-ms:10000}",
            initialDelayString = "${like.count.drain-initial-delay-ms:15000}")
    @DistributedScheduledLock(key = MAINTENANCE_LOCK, leaseSeconds = 120)
    public void drainScheduled() {
        try {
            likeCountService.drainOnce();
        } catch (Exception e) {
            // 排水失败保留 WAL，下一轮重放；定时任务异常不能打爆调度线程。
            log.error("点赞计数定时排水失败", e);
        }
    }

    /**
     * 手动触发一轮排水；返回 false 表示有 WAL 积压或 Redis 异常。
     *
     * @return true=本轮结束且无遗留 WAL；false=失败/积压
     */
    @DistributedScheduledLock(key = MAINTENANCE_LOCK, leaseSeconds = 120)
    public boolean drainNow() {
        return likeCountService.drainOnce();
    }

    /**
     * 定时全量对账：默认每小时一次，首次延迟 5 分钟。
     */
    @Scheduled(fixedDelayString = "${like.count.reconcile-interval-ms:3600000}",
            initialDelayString = "${like.count.reconcile-initial-delay-ms:300000}")
    @DistributedScheduledLock(key = MAINTENANCE_LOCK, leaseSeconds = 300)
    public void reconcileScheduled() {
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
        return likeCountService.reconcile();
    }
}
