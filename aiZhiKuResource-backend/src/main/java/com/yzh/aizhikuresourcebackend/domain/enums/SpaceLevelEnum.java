package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.Getter;

/**
 * 空间级别枚举
 *
 * @author yzh
 * @since 2026-04-22 16:55:02
 */

@Getter
public enum SpaceLevelEnum {

    COMMON("普通版", 0, 100, 100L * 1024 * 1024),

    PROFESSIONAL("专业版", 1, 1000, 1000L * 1024 * 1024),

    FLAGSHIP("旗舰版", 2, 10000, 10000L * 1024 * 1024);

    private final String text;

    private final int value;

    private final long maxCount;

    private final long maxSize;

    /**
     * 创建枚举
     *
     * @param text     空间名
     * @param value    空间值
     * @param maxCount 最大空间数
     * @param maxSize  最大空间大小
     */
    SpaceLevelEnum(String text, int value, long maxCount, long maxSize) {
        this.text = text;
        this.value = value;
        this.maxCount = maxCount;
        this.maxSize = maxSize;
    }

    public static SpaceLevelEnum getEnumByValue(Integer value) {
        if (value == null) {
            return null;
        }
        for (SpaceLevelEnum anEnum : SpaceLevelEnum.values()) {
            if (anEnum.value == value) {
                return anEnum;
            }
        }
        return null;
    }

}