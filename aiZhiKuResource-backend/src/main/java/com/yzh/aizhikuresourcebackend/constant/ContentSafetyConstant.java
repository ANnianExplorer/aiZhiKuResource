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
     * redis 队列 key
     */
    String REVIEW_QUEUE_KEY = "aiZhiKu:content-safety:review-queue";
    String RETRY_QUEUE_KEY  = "aiZhiKu:content-safety:review-queue:retry";
}
