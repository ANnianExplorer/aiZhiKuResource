package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.Getter;

/**
 * 点赞写入模式。
 *
 * <p>三条压测对照入口各绑定一个模式；模式只决定写路径，不改变命令契约。
 * Stage 1 只有 {@link #MYSQL} 可用，{@link #REDIS} 和 {@link #MQ} 先保留入口。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Getter
public enum LikeWriteMode {

    MYSQL("mysql", "MySQL 同步"),
    REDIS("redis", "Redis 计数"),
    MQ("mq", "RocketMQ 异步");

    private final String value;
    private final String text;

    LikeWriteMode(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 按字符串值查找模式。
     *
     * @param value 模式值
     * @return 匹配的枚举；无匹配返回 null
     */
    public static LikeWriteMode getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (LikeWriteMode mode : values()) {
            if (mode.value.equals(value)) {
                return mode;
            }
        }
        return null;
    }
}
