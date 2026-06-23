package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;
/**
 * 互动类型枚举
 *
 * @author yzh
 * @since 2026/6/23
 */
@Getter
@AllArgsConstructor
public enum InteractionTypeEnum {

    LIKE("like", "点赞"),

    FAVORITE("favorite", "收藏");


    private final String value;
    private final String text;

    /**
     * 根据 value 获取枚举
     *
     * @param value value
     * @return 枚举
     */
    public static InteractionTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (InteractionTypeEnum type : InteractionTypeEnum.values()) {
            if (type.getValue().equals(value)) {
                return type;
            }
        }
        return null;
    }
}
