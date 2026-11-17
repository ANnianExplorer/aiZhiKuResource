package com.yzh.aizhikuresourcebackend.service.like;

/**
 * 计数排水批次落库结果。
 *
 * @author yzh
 * @since 2026/11/17
 */
public enum LikeCountBatchApplyResult {

    /** 本批首次应用成功。 */
    APPLIED,

    /** 批次号已存在，说明之前已经提交过；本次跳过累加。 */
    DUPLICATE
}
