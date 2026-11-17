package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 计数对账报告。
 *
 * <p>报告字段固定，便于人工复核和压测后“停流差为 0”的可复现断言。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LikeCountReconcileVO {

    /** CLEAN / FIXED / SKIPPED / DISABLED / FAILED / BUSY */
    private String status;

    /** 参与对账的资源数（检查点行 + 关系聚合 + 在途 delta 的并集） */
    private int scanned;

    /** 与事实值不一致的资源数 */
    private int mismatched;

    /** 实际写回的资源数 */
    private int updated;

    /** 因存在在途 delta 而跳过的资源数 */
    private int skippedPending;

    /** 修复前的绝对差之和 */
    private long diffAbsSum;

    /** 耗时（毫秒） */
    private long durationMs;

    /** 开始时间 */
    private String startedAt;

    /** 结束时间 */
    private String finishedAt;

    /**
     * 维护锁被占用时的报告。
     *
     * @return BUSY 报告
     */
    public static LikeCountReconcileVO busy() {
        return new LikeCountReconcileVO("BUSY", 0, 0, 0, 0, 0, 0, null, null);
    }

    /**
     * 开关关闭时的报告。
     *
     * @return DISABLED 报告
     */
    public static LikeCountReconcileVO disabled() {
        return new LikeCountReconcileVO("DISABLED", 0, 0, 0, 0, 0, 0, null, null);
    }
}
