package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.Getter;

/**
 * 点赞写命令限流算法。
 *
 * <p>{@link #FIXED} 是 Stage 2 的固定窗口，单窗口内严格限制，但窗口边界
 * 可能出现 2 倍突发；{@link #SLIDING} 用 Redis ZSET 维护请求时间线，
 * 保证任意连续窗口内不超过配置值，代价是每条命令多一次 ZSET 操作。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Getter
public enum LikeRateLimitAlgorithm {

    FIXED("fixed", "固定窗口"),
    SLIDING("sliding", "滑动窗口");

    private final String value;
    private final String text;

    LikeRateLimitAlgorithm(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 按字符串值查找算法。
     *
     * @param value 算法值
     * @return 匹配的枚举；无匹配返回 null
     */
    public static LikeRateLimitAlgorithm getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (LikeRateLimitAlgorithm algorithm : values()) {
            if (algorithm.value.equals(value)) {
                return algorithm;
            }
        }
        return null;
    }
}
