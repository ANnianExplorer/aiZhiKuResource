package com.yzh.aizhikuresourcebackend.domain.enums.ai;

import lombok.Getter;

/**
 * AI 审核最终阶段枚举
 *
 * @author yzh
 * @since 2026/8/5 13:06
 */
@Getter
public enum AiAuditFinalVerdictEnum {

    AUTO_APPROVE("auto_approve", "自动通过"),
    AUTO_REJECT("auto_reject", "自动拒绝"),
    ESCALATE("escalate", "人工审核");

    private final String value;
    private final String text;

    AiAuditFinalVerdictEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 根据 value 获取枚举
     *
     * @param value value
     * @return 枚举
     */
    public static AiAuditFinalVerdictEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (AiAuditFinalVerdictEnum type : AiAuditFinalVerdictEnum.values()) {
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
        AiAuditFinalVerdictEnum[] types = AiAuditFinalVerdictEnum.values();
        String[] values = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            values[i] = types[i].getValue();
        }
        return values;
    }
}