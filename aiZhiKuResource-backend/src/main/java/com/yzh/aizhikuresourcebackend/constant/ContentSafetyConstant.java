package com.yzh.aizhikuresourcebackend.constant;

/**
 * 资源上传时通过IMS审查的常量字段
 *
 * @author yzh
 * @since 2026/8/5
 **/
public interface ContentSafetyConstant {

    /**
     * IMS 三档结果字面量（腾讯云返回首字母大写字符串）
     */
    String IMS_PASS   = "Pass";
    String IMS_REVIEW = "Review";
    String IMS_BLOCK  = "Block";

    /**
     * 存到 content_violation_log.riskLevel 的规范化枚举（小写，遵循项目枚举命名习惯）
     */
    String LEVEL_REVIEW = "review";
    String LEVEL_BLOCK  = "block";

    /**
     * ⚠️ 2026-08-07 已废弃（review-queue 消费端决策 B 落地）：Review 级不再入队，
     * 改由 ContentViolationRecheckScheduler 定时扫描 content_violation_log 触发 Layer 2 复核（查表比队列可靠）。
     * 常量保留仅为历史参考；Redis 中存量积压数据可手动清理（DEL aiZhiKu:content-safety:review-queue）。
     */
    String REVIEW_QUEUE_KEY = "aiZhiKu:content-safety:review-queue";
    String RETRY_QUEUE_KEY  = "aiZhiKu:content-safety:review-queue:retry";
}
