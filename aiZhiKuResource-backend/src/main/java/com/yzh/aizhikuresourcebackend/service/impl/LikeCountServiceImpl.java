package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceLikeCount;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountAggregateVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountReconcileVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountStatusVO;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCacheStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCountField;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCountStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeMetrics;
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.mapper.LikeCommandReceiptMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceInteractionMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceLikeCountMapper;
import com.yzh.aizhikuresourcebackend.service.LikeCountService;
import com.yzh.aizhikuresourcebackend.service.like.LikeCountBatchApplier;
import com.yzh.aizhikuresourcebackend.service.like.LikeCountBatchApplyResult;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Stage 3 实时计数实现。
 *
 * <p>职责边界：
 * <ul>
 *   <li>读：{@code base + delta}，base miss 时回源检查点并带租约回填；</li>
 *   <li>写：命令提交后只追加 delta，不阻塞已提交的点赞；</li>
 *   <li>排水：HSCAN → 原子取走 → WAL → 幂等批次落库 → ack；</li>
 *   <li>对账：先排水，再以关系表 COUNT(*) 覆盖检查点，跳过在途 delta。</li>
 * </ul>
 *
 * <p>所有 Redis/DB 维护异常在这里降级并打点，不回抛给已经完成的点赞命令
 * （决策 D15/D22）。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Service
@Slf4j
public class LikeCountServiceImpl implements LikeCountService {

    @Resource
    private LikeCountStore countStore;

    @Resource
    private LikeCacheStore cacheStore;

    @Resource
    private LikeStore likeStore;

    @Resource
    private LikeCommandReceiptMapper receiptMapper;

    @Resource
    private LikeProperties properties;

    @Resource
    private LikeCountBatchApplier batchApplier;

    @Resource
    private ResourceLikeCountMapper countMapper;

    @Resource
    private ResourceInteractionMapper interactionMapper;

    @Resource
    private LikeMetrics metrics;

    @Resource
    private MeterRegistry meterRegistry;

    /**
     * 注册待排水字段数 Gauge；Redis 异常时 supplier 返回 -1，不阻断指标采集。
     */
    @PostConstruct
    void registerPendingGauge() {
        Gauge.builder("like.count.pending", countStore, store -> (double) store.pendingFields())
                .description("待排水的点赞计数资源字段数")
                .register(meterRegistry);
    }

    @Override
    public long getCount(String targetType, long targetId) {
        return getCount(targetType, targetId, false);
    }

    @Override
    public long getCount(String targetType, long targetId, boolean fresh) {
        LikeProperties.Count cfg = properties.getCount();
        if (cfg.isBatchEnabled()) {
            return getEffectiveCount(targetType, targetId, cfg, fresh);
        }
        if (!cfg.isEnabled()) {
            // 回退路径：实时计数关闭时直读 MySQL 检查点，行为与 Stage 1 一致。
            return likeStore.count(targetType, targetId);
        }
        long base = loadBase(targetType, targetId, cfg);
        long delta = countStore.getDelta(targetType, targetId).orElse(0L);
        return Math.max(0L, base + delta);
    }

    /**
     * 批量模式有效计数：检查点 + countPending 的同一快照，短 TTL 缓存。
     *
     * <p>检查点缺行时回源关系事实并记录异常；不在这里创建检查点，
     * 避免把尚待 worker 应用的增量重复计入基线。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param cfg        计数配置
     * @param fresh      true=跳过缓存，直接读主库快照
     * @return 非负有效计数
     */
    private long getEffectiveCount(String targetType, long targetId,
                                   LikeProperties.Count cfg, boolean fresh) {
        OptionalLong cached = fresh ? OptionalLong.empty()
                : cacheStore.getCount(targetType, targetId);
        if (cached.isPresent()) {
            metrics.cache("count", "hit");
            return Math.max(0L, cached.getAsLong());
        }
        metrics.cache("count", fresh ? "fresh" : "miss");
        boolean leased = !fresh && cacheStore.tryAcquireCountLease(targetType, targetId);
        Long effective = countMapper.selectEffectiveCount(targetType, targetId);
        if (effective == null) {
            long facts = interactionMapper.countLikes(targetType, targetId);
            long pending = receiptMapper.countPendingForTarget(targetType, targetId);
            if (facts > 0 || pending > 0) {
                log.error("批量计数检查点缺行，已回源关系事实: target={}:{} facts={} pending={}",
                        targetType, targetId, facts, pending);
            }
            effective = facts;
        }
        long value = Math.max(0L, effective);
        if (leased) {
            cacheStore.putCount(targetType, targetId, value,
                    cfg.getEffectiveTtlSeconds(), cfg.getEffectiveJitterSeconds());
        }
        return value;
    }

    @Override
    public void addDelta(String targetType, long targetId, int delta) {
        if (properties.getCount().isBatchEnabled()) {
            // 批量模式的增量已经在回执 countPending 中，禁止再写旧 Redis delta。
            return;
        }
        if (!properties.getCount().isEnabled()) {
            return;
        }
        // 失败只记指标，不回抛：关系/状态/回执已经提交，计数由排水/对账收敛。
        countStore.addDelta(targetType, targetId, delta);
    }

    @Override
    public void deleteBase(String targetType, long targetId) {
        // 即使实时计数已关闭也执行：清掉之前启用时留下的 base，避免回退读脏。
        countStore.deleteBase(targetType, targetId);
    }

    /**
     * 读取 base：缓存 → 租约 → MySQL 检查点。
     *
     * <p>回填使用 {@code SET NX}，不覆盖排水刚 {@code INCRBY} 的新值；
     * 抢不到租约时直接回源但不回填，避免过期瞬间重复写。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param cfg        计数配置
     * @return 检查点值
     */
    private long loadBase(String targetType, long targetId, LikeProperties.Count cfg) {
        OptionalLong cached = countStore.getBase(targetType, targetId);
        if (cached.isPresent()) {
            return cached.getAsLong();
        }
        boolean leased = countStore.tryAcquireBaseLease(targetType, targetId,
                cfg.getBaseLeaseMillis());
        long db = likeStore.count(targetType, targetId);
        if (leased) {
            countStore.putBaseIfAbsent(targetType, targetId, db, withJitter(cfg));
        } else {
            metrics.countAccess("base", "lease_skip");
        }
        return db;
    }

    @Override
    public boolean drainOnce() {
        LikeProperties.Count cfg = properties.getCount();
        if (cfg.isBatchEnabled()) {
            // 批量模式的 drain 由 LikeCountScheduler 直接调用 countPending worker。
            return receiptMapper.countPendingAll() == 0;
        }
        if (!cfg.isEnabled() || !cfg.isDrainEnabled()) {
            return true;
        }

        // 先恢复遗留 WAL：如果上一轮在“DB 提交、WAL 删除”之间崩溃，这里会幂等跳过。
        if (!recoverWal(cfg)) {
            metrics.countDrain("skipped");
            return false;
        }

        boolean appliedAny = false;
        for (int round = 0; round < Math.max(1, cfg.getDrainMaxBatches()); round++) {
            Set<String> fields = countStore.scanDeltaFields(cfg.getDrainBatchSize());
            if (fields.isEmpty()) {
                break;
            }

            String batchId = UUID.randomUUID().toString();
            int taken = 0;
            for (String field : fields) {
                LikeCountField parsed = LikeCountField.parse(field);
                if (parsed == null) {
                    // 非法字段无法对账，直接删除；正常写入不会产生这种字段。
                    countStore.deleteDeltaField(field);
                    log.warn("删除非法点赞计数 delta 字段: {}", field);
                    continue;
                }

                ensureBase(parsed, cfg);
                LikeCountStore.TakeResult result = countStore.takeDelta(
                        parsed.targetType(), parsed.targetId(), batchId, cfg.getWalTtlHours());
                switch (result.status()) {
                    case TAKEN -> taken++;
                    case INVALID_BASE -> {
                        // base 脏值：删掉后下一轮回源重建，delta 保留。
                        countStore.deleteBase(parsed.targetType(), parsed.targetId());
                        log.warn("删除脏 base，等待重建: {}", field);
                    }
                    case INVALID_DELTA -> {
                        // delta 脏值无法安全应用：删除字段，交给全量对账从关系表修复。
                        countStore.deleteDeltaField(field);
                        metrics.countDrain("failed");
                        log.warn("删除脏 delta 字段，等待对账修复: {}", field);
                    }
                    case ERROR -> {
                        metrics.countDrain("failed");
                        countStore.deleteWal(batchId);
                        return false;
                    }
                    default -> {
                        // NO_DELTA / BASE_MISSING：本字段留到下一轮。
                    }
                }
            }

            if (taken == 0) {
                // 本轮没有取走任何增量（例如 base 全部缺失），避免 HSCAN 反复扫同一批。
                countStore.deleteWal(batchId);
                break;
            }

            Map<String, Long> entries = countStore.readWal(batchId);
            if (entries.isEmpty()) {
                countStore.deleteWal(batchId);
                continue;
            }

            try {
                LikeCountBatchApplyResult result = batchApplier.applyBatch(batchId, entries);
                // APPLIED 和 DUPLICATE 都代表 DB 侧已经承接这批增量，可以安全 ack。
                countStore.deleteWal(batchId);
                metrics.countDrain(result == LikeCountBatchApplyResult.APPLIED
                        ? "applied" : "duplicate");
                appliedAny = true;
            } catch (Exception e) {
                metrics.countDrain("failed");
                log.error("点赞计数排水落库失败，WAL 保留待重放: batch={}", batchId, e);
                return false;
            }
        }

        if (appliedAny) {
            cleanupAppliedBatches(cfg);
        }
        return !countStore.hasWal();
    }

    /**
     * 恢复遗留 WAL。
     *
     * @param cfg 计数配置
     * @return true=本轮扫描到的 WAL 都已处理且无遗留
     */
    private boolean recoverWal(LikeProperties.Count cfg) {
        List<String> keys = countStore.scanWalKeys(Math.max(1, cfg.getDrainMaxBatches()));
        for (String key : keys) {
            String batchId = key.substring(key.lastIndexOf(':') + 1);
            if (batchId.isBlank()) {
                log.warn("点赞计数 WAL key 非法，跳过: {}", key);
                continue;
            }
            Map<String, Long> entries = countStore.readWal(batchId);
            if (entries.isEmpty()) {
                countStore.deleteWal(batchId);
                continue;
            }
            try {
                LikeCountBatchApplyResult result = batchApplier.applyBatch(batchId, entries);
                countStore.deleteWal(batchId);
                metrics.countDrain(result == LikeCountBatchApplyResult.APPLIED
                        ? "applied" : "duplicate");
            } catch (Exception e) {
                metrics.countDrain("failed");
                log.error("恢复点赞计数 WAL 失败: batch={}", batchId, e);
                return false;
            }
        }
        return !countStore.hasWal();
    }

    /**
     * 确保 base 存在；缺失时先用检查点初始化，再取 delta。
     *
     * @param field 资源字段
     * @param cfg   计数配置
     */
    private void ensureBase(LikeCountField field, LikeProperties.Count cfg) {
        if (countStore.hasBase(field.targetType(), field.targetId())) {
            return;
        }
        long checkpoint = likeStore.count(field.targetType(), field.targetId());
        countStore.putBaseIfAbsent(field.targetType(), field.targetId(),
                checkpoint, withJitter(cfg));
    }

    @Override
    public LikeCountReconcileVO reconcile() {
        LikeProperties.Count cfg = properties.getCount();
        long startMs = System.currentTimeMillis();
        String startedAt = LocalDateTime.now().toString();
        if (cfg.isBatchEnabled()) {
            // 批量模式的绝对值修复必须在停写维护窗口执行；在线不覆盖检查点。
            metrics.countReconcile("disabled");
            return LikeCountReconcileVO.disabled();
        }
        if (!cfg.isEnabled() || !cfg.isReconcileEnabled()) {
            metrics.countReconcile("disabled");
            return LikeCountReconcileVO.disabled();
        }

        try {
            // 先排水：WAL 未清时不做绝对值覆盖，避免“WAL 重放 + 对账覆盖”双计。
            if (!drainOnce()) {
                metrics.countReconcile("skipped");
                return new LikeCountReconcileVO("SKIPPED", 0, 0, 0,
                        (int) Math.max(0L, countStore.pendingFields()), 0,
                        System.currentTimeMillis() - startMs, startedAt,
                        LocalDateTime.now().toString());
            }

            Map<String, Long> truth = loadTruth();
            List<ResourceLikeCount> rows = countMapper.selectList(
                    new LambdaQueryWrapper<ResourceLikeCount>());
            Map<String, ResourceLikeCount> rowMap = new HashMap<>();
            rows.forEach(row -> rowMap.put(
                    LikeCountField.of(row.getTargetType(), row.getTargetId()), row));

            Set<String> fields = new LinkedHashSet<>(truth.keySet());
            fields.addAll(rowMap.keySet());
            // delta 中可能还有“取消到 0、检查点行不存在”的字段，一并纳入扫描。
            fields.addAll(countStore.scanDeltaFields(0));

            int mismatched = 0;
            int updated = 0;
            int skippedPending = 0;
            long diffAbsSum = 0L;
            for (String field : fields) {
                LikeCountField parsed = LikeCountField.parse(field);
                if (parsed == null) {
                    continue;
                }
                if (countStore.hasDelta(parsed.targetType(), parsed.targetId())) {
                    // 有在途增量：事实值可能已包含它，覆盖检查点会与排水叠加，跳过。
                    skippedPending++;
                    continue;
                }

                long desired = truth.getOrDefault(field, 0L);
                ResourceLikeCount row = rowMap.get(field);
                long current = row == null || row.getLikeCount() == null
                        ? 0L : row.getLikeCount();
                if (row == null && desired == 0L) {
                    continue;
                }
                if (current == desired) {
                    continue;
                }

                mismatched++;
                diffAbsSum += Math.abs(desired - current);
                countMapper.setCount(parsed.targetType(), parsed.targetId(), desired);
                // 检查点已覆盖，读缓存必须失效，下一次读回源新值。
                countStore.deleteBase(parsed.targetType(), parsed.targetId());
                updated++;
            }

            String status = updated > 0 ? "FIXED" : "CLEAN";
            metrics.countReconcile(updated > 0 ? "fixed" : "clean");
            return new LikeCountReconcileVO(status, fields.size(), mismatched, updated,
                    skippedPending, diffAbsSum, System.currentTimeMillis() - startMs,
                    startedAt, LocalDateTime.now().toString());
        } catch (Exception e) {
            metrics.countReconcile("failed");
            log.error("点赞计数对账失败", e);
            return new LikeCountReconcileVO("FAILED", 0, 0, 0, 0, 0,
                    System.currentTimeMillis() - startMs, startedAt,
                    LocalDateTime.now().toString());
        }
    }

    /**
     * 关系表聚合，作为对账事实值。
     *
     * @return field → COUNT(*)
     */
    private Map<String, Long> loadTruth() {
        List<LikeCountAggregateVO> aggregates = interactionMapper.aggregateLikeCounts();
        Map<String, Long> truth = new HashMap<>();
        for (LikeCountAggregateVO aggregate : aggregates) {
            if (aggregate == null || aggregate.getTargetType() == null
                    || aggregate.getTargetId() == null) {
                continue;
            }
            long total = aggregate.getTotal() == null ? 0L : aggregate.getTotal();
            truth.put(LikeCountField.of(aggregate.getTargetType(), aggregate.getTargetId()), total);
        }
        return truth;
    }

    @Override
    public LikeCountStatusVO status() {
        LikeProperties.Count cfg = properties.getCount();
        long pendingReceipts = cfg.isBatchEnabled() ? receiptMapper.countPendingAll() : 0L;
        long oldestPending = cfg.isBatchEnabled() ? receiptMapper.oldestPendingSeconds() : 0L;
        return new LikeCountStatusVO(cfg.isEnabled(), cfg.isDrainEnabled(),
                cfg.isReconcileEnabled(), countStore.pendingFields(), countStore.hasWal(),
                cfg.isBatchEnabled(), pendingReceipts, oldestPending);
    }

    /**
     * 清理过期幂等批次；保留期必须大于 WAL TTL。
     *
     * @param cfg 计数配置
     */
    private void cleanupAppliedBatches(LikeProperties.Count cfg) {
        try {
            Date before = Date.from(Instant.now()
                    .minus(Math.max(1, cfg.getAppliedBatchRetentionDays()), ChronoUnit.DAYS));
            int deleted = batchApplier.cleanup(before);
            if (deleted > 0) {
                log.info("清理过期点赞计数批次: deleted={}", deleted);
            }
        } catch (Exception e) {
            log.warn("清理过期点赞计数批次失败", e);
        }
    }

    /**
     * base TTL 加随机抖动，避免同批 key 同一秒过期。
     *
     * @param cfg 计数配置
     * @return 至少 1 秒
     */
    private static int withJitter(LikeProperties.Count cfg) {
        int jitter = cfg.getBaseJitterSeconds() > 0
                ? ThreadLocalRandom.current().nextInt(cfg.getBaseJitterSeconds() + 1)
                : 0;
        return Math.max(1, cfg.getBaseTtlSeconds() + jitter);
    }
}
