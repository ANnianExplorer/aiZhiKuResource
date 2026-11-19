package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.domain.entity.LikeCommandReceipt;
import com.yzh.aizhikuresourcebackend.manager.like.LikeCountField;
import com.yzh.aizhikuresourcebackend.mapper.LikeCommandReceiptMapper;
import com.yzh.aizhikuresourcebackend.mapper.LikeCountAppliedBatchMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceLikeCountMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把计数增量幂等写入 MySQL 检查点。
 *
 * <p>支持两条路径：
 * <ul>
 *   <li>Phase B1：领取回执 {@code countPending}，按目标汇总带符号增量，更新检查点
 *       并清标记；领取/更新/清标记同一事务。</li>
 *   <li>旧 Stage 3：Redis delta + WAL 批次号幂等应用，保留给回退和对照。</li>
 * </ul>
 *
 * <p>必须独立成 Bean：{@code @Transactional} 走 Spring 代理，调用方自调用不会开启事务。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Service
@Slf4j
public class LikeCountBatchApplier {

    @Resource
    private LikeCountAppliedBatchMapper batchMapper;

    @Resource
    private LikeCommandReceiptMapper receiptMapper;

    @Resource
    private ResourceLikeCountMapper countMapper;

    /**
     * 幂等应用一批 delta。
     *
     * @param batchId 批次号
     * @param entries field → delta；空批次直接判为 DUPLICATE（无需写库）
     * @return 应用结果
     */
    @Transactional(rollbackFor = Exception.class, timeout = 5)
    public LikeCountBatchApplyResult applyBatch(String batchId, Map<String, Long> entries) {
        if (entries == null || entries.isEmpty()) {
            return LikeCountBatchApplyResult.DUPLICATE;
        }

        int inserted = batchMapper.insertIgnore(batchId, entries.size());
        if (inserted == 0) {
            // DB 已提交过本批，WAL 只是还没删；调用方按成功处理并 ack。
            return LikeCountBatchApplyResult.DUPLICATE;
        }

        entries.forEach((field, delta) -> {
            LikeCountField parsed = LikeCountField.parse(field);
            if (parsed == null || delta == null || delta == 0L) {
                log.warn("跳过非法计数排水条目: batch={} field={} delta={}", batchId, field, delta);
                return;
            }
            int value = clampToInt(delta);
            countMapper.addCount(parsed.targetType(), parsed.targetId(), value);
        });
        return LikeCountBatchApplyResult.APPLIED;
    }

    /**
     * 领取并应用一批 countPending 回执。
     *
     * <p>领取、检查点累加、清标记在同一个事务：
     * <ul>
     *   <li>任一目标缺检查点 → 整批回滚，回执保持待计数，由告警/停写修复处理；</li>
     *   <li>成功后检查点与 countPending 同时提交，崩溃不会留下半批；</li>
     *   <li>增量为带符号 BIGINT，不在单批内做 GREATEST 截断。</li>
     * </ul>
     *
     * @param limit 单批回执上限
     * @return 本批成功应用的回执数
     */
    @Transactional(rollbackFor = Exception.class, timeout = 5)
    public int applyPendingBatch(int limit) {
        int size = Math.max(1, limit);
        List<LikeCommandReceipt> pending = receiptMapper.selectPendingCountsForUpdate(size);
        if (pending.isEmpty()) {
            return 0;
        }

        // 同一目标可能有多条回执（连续点赞/取消），先汇总成带符号净增量。
        Map<String, Long> deltas = new LinkedHashMap<>();
        for (LikeCommandReceipt receipt : pending) {
            String field = LikeCountField.of(receipt.getTargetType(), receipt.getTargetId());
            long delta = receipt.getDesiredState() != null && receipt.getDesiredState() == 1 ? 1L : -1L;
            deltas.merge(field, delta, Long::sum);
        }

        // 固定目标顺序，避免多实例批量事务以不同顺序锁检查点行。
        List<String> fields = new ArrayList<>(deltas.keySet());
        fields.sort(Comparator.naturalOrder());
        for (String field : fields) {
            LikeCountField parsed = LikeCountField.parse(field);
            if (parsed == null) {
                throw new IllegalStateException("非法计数目标: " + field);
            }
            long delta = deltas.get(field);
            int updated = delta == 0L
                    ? countMapper.countRow(parsed.targetType(), parsed.targetId())
                    : countMapper.addSignedCount(parsed.targetType(), parsed.targetId(), delta);
            if (updated == 0) {
                throw new IllegalStateException("计数检查点缺行，整批回滚: " + field);
            }
        }

        List<Long> ids = pending.stream().map(LikeCommandReceipt::getId).toList();
        int cleared = receiptMapper.clearPending(ids);
        if (cleared != ids.size()) {
            log.warn("批量计数清理标记行数不一致: expected={}, actual={}", ids.size(), cleared);
        }
        return ids.size();
    }

    /**
     * 清理过期幂等批次。
     *
     * @param before 早于该时间的记录删除
     * @return 删除行数
     */
    @Transactional(rollbackFor = Exception.class)
    public int cleanup(java.util.Date before) {
        return batchMapper.deleteBefore(before);
    }

    /**
     * delta 落库使用 int 入参；单批超大增量做饱和处理，避免溢出为负。
     *
     * @param delta 长整型增量
     * @return int 增量
     */
    private static int clampToInt(long delta) {
        if (delta > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        if (delta < Integer.MIN_VALUE) {
            return Integer.MIN_VALUE;
        }
        return (int) delta;
    }
}
