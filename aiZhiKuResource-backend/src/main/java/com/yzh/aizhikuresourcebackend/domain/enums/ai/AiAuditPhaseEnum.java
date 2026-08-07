package com.yzh.aizhikuresourcebackend.domain.enums.ai;

import lombok.Getter;

/**
 * AI 审核阶段枚举
 *
 * @author yzh
 * @since 2026/8/5
 */
@Getter
public enum AiAuditPhaseEnum {

    UPLOAD("upload", "上传"),
    SHARE_APPLY("share_apply", "分享申请"),
    REPORT_RECHECK("report_recheck", "举报复核"),
    /**
     * ⚠️ 2026-08-07 review-queue 消费端（ContentViolationRecheckScheduler）：IMS Review 级疑似违规触发的 Layer 2 复核
     */
    IMS_REVIEW("ims_review", "IMS 疑似复核");

    private final String value;
    private final String text;

    AiAuditPhaseEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 根据 value 获取枚举
     *
     * @param value value
     * @return 枚举
     */
    public static AiAuditPhaseEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (AiAuditPhaseEnum type : AiAuditPhaseEnum.values()) {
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
        AiAuditPhaseEnum[] types = AiAuditPhaseEnum.values();
        String[] values = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            values[i] = types[i].getValue();
        }
        return values;
    }
}