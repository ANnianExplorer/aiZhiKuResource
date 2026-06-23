package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 评论消息类型枚举
 *
 * @author yzh
 * @since 2026/6/23
 */
@Getter
@AllArgsConstructor
public enum CommentMessageTypeEnum {

    REPLY("reply", "回复"),
    LIKE("like", "点赞");

    private final String value;
    private final String text;

    /**
     * 根据 value 获取枚举
     *
     * @param value value
     * @return 枚举
     */
    public static CommentMessageTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (CommentMessageTypeEnum type : CommentMessageTypeEnum.values()) {
            if (type.getValue().equals(value)) {
                return type;
            }
        }
        return null;
    }
}