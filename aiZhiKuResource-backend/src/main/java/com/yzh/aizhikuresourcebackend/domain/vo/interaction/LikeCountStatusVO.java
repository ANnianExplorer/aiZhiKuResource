package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 实时计数管理端状态。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Data
@AllArgsConstructor
public class LikeCountStatusVO {

    /** 实时计数总开关 */
    private boolean enabled;

    /** 排水开关 */
    private boolean drainEnabled;

    /** 对账开关 */
    private boolean reconcileEnabled;

    /** 待排水资源字段数；Redis 异常为 -1 */
    private long pendingFields;

    /** 是否有未确认 WAL */
    private boolean walPending;

    /** 是否启用 Phase B1 批量计数 */
    private boolean batchEnabled;

    /** 待计数回执数（批量模式） */
    private long pendingReceipts;

    /** 最老待计数回执年龄（秒，批量模式） */
    private long oldestPendingSeconds;
}
