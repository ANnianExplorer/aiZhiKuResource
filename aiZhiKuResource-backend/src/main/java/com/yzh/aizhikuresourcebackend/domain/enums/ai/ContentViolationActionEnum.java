package com.yzh.aizhikuresourcebackend.domain.enums.ai;

import lombok.Getter;

/**
 * 内容安全ims日志记录行为枚举
 *
 * @author yzh
 * @since 2026/8/5
 **/
@Getter
public enum ContentViolationActionEnum {

    /**
     * ⚠️ 2026-08-07 处置语义变更（用户决策）：违规资源不再软删（isDelete=1 会让管理端/用户都看不到内容），
     * 改为标记"审核不通过"（reviewStatus=REJECT）——资源保留，管理端列表与空间属主可见（含原因）。
     * 旧 SOFT_DELETE 枚举保留仅为历史数据兼容（存量日志值仍为 soft_delete，已回填为 reject_mark）。
     */
    REJECT_MARK("reject_mark", "审核不通过"),
    SOFT_DELETE("soft_delete", "软删除"),
    NOTIFY_ONLY("notify_only", "仅通知"),
    QUARANTINE("quarantine", "人工复审");

    private final String value;
    private final String text;

    ContentViolationActionEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 根据 value 获取枚举
     *
     * @param value value
     * @return 枚举
     */
    public static ContentViolationActionEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (ContentViolationActionEnum type : ContentViolationActionEnum.values()) {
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
        ContentViolationActionEnum[] types = ContentViolationActionEnum.values();
        String[] values = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            values[i] = types[i].getValue();
        }
        return values;
    }
}
