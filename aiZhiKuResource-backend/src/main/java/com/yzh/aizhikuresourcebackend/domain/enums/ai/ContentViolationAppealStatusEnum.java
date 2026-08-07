package com.yzh.aizhikuresourcebackend.domain.enums.ai;

import lombok.Getter;

/**
 * 违规复核申请状态枚举
 *
 * <p>流转：pending（用户提交）→ approved（管理员同意恢复资源）| rejected（管理员驳回，可再次申请）。
 *
 * @author yzh
 * @since 2026/8/7
 */
@Getter
public enum ContentViolationAppealStatusEnum {

    /**
     * 复核中（用户已提交，等待管理员处理）
     */
    PENDING("pending", "复核中"),

    /**
     * 已同意恢复（管理员确认误判，资源已恢复）
     */
    APPROVED("approved", "已同意恢复"),

    /**
     * 已驳回（管理员维持违规判定，remark 回显原因）
     */
    REJECTED("rejected", "已驳回");

    private final String value;
    private final String text;

    ContentViolationAppealStatusEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 根据 value 获取枚举
     */
    public static ContentViolationAppealStatusEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (ContentViolationAppealStatusEnum type : ContentViolationAppealStatusEnum.values()) {
            if (type.getValue().equals(value)) {
                return type;
            }
        }
        return null;
    }

    /**
     * 获取全部值集合
     */
    public static String[] getValues() {
        ContentViolationAppealStatusEnum[] types = ContentViolationAppealStatusEnum.values();
        String[] values = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            values[i] = types[i].getValue();
        }
        return values;
    }
}
