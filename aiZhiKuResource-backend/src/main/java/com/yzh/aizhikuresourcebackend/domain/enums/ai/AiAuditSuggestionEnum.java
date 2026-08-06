package com.yzh.aizhikuresourcebackend.domain.enums.ai;

import lombok.Getter;

/**
 * AI 审核建议枚举
 *
 * @author yzh
 * @since 2026/8/5 13:06
 */
@Getter
public enum AiAuditSuggestionEnum {

    PASS("pass", "自动通过"),
    REVIEW("review", "人工复审"),
    BLOCK("block", "违规拦截");

    private final String value;
    private final String text;

    AiAuditSuggestionEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 根据 value 获取枚举
     *
     * @param value value
     * @return 枚举
     */
    public static AiAuditSuggestionEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (AiAuditSuggestionEnum type : AiAuditSuggestionEnum.values()) {
            if (type.getValue().equals(value)) {
                return type;
            }
        }
        return null;
    }
    /**
     * 获取资源类型集合
     */
    public static String[] getValues() {
        AiAuditSuggestionEnum[] types = AiAuditSuggestionEnum.values();
        String[] values = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            values[i] = types[i].getValue();
        }
        return values;
    }
}