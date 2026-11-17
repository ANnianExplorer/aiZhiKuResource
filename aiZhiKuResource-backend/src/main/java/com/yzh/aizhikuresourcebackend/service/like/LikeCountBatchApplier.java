package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.manager.like.LikeCountField;
import com.yzh.aizhikuresourcebackend.mapper.LikeCountAppliedBatchMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceLikeCountMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * 把一批 Redis delta 幂等写入 MySQL 检查点。
 *
 * <p>必须独立成 Bean：{@code @Transactional} 走 Spring 代理，排水服务内部
 * {@code this.applyBatch()} 自调用不会开启事务。
 *
 * <p>幂等顺序：先 {@code INSERT IGNORE} 批次号，再累加检查点。两步在同一事务：
 * <ul>
 *   <li>批次号已存在 → 整个事务不写检查点，返回 {@link LikeCountBatchApplyResult#DUPLICATE}；</li>
 *   <li>批次号首次插入 → 逐条原子累加，成功后由调用方删除 WAL；</li>
 *   <li>中途异常 → 事务回滚，批次号也不保留，WAL 重放可安全重试。</li>
 * </ul>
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
