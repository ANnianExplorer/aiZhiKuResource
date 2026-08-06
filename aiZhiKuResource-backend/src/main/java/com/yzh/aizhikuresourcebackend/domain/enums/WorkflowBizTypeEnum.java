package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.Getter;

/**
 * 工作流业务类型枚举（workflow_instance.bizType 值域）
 * <p>
 * picture/document/video 与 ResourceTypeEnum 同值（资源审核工作流），
 * resource_share 为跨空间共享申请专属类型（不触发 AI 审核，见 AI 审核决策留档）。
 *
 * @author yzh
 * @since 2026/8/6
 */
@Getter
public enum WorkflowBizTypeEnum {

    PICTURE("picture", "图片"),
    DOCUMENT("document", "文档"),
    VIDEO("video", "视频"),
    RESOURCE_SHARE("resource_share", "跨空间共享");

    private final String value;
    private final String text;

    WorkflowBizTypeEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 根据 value 获取枚举
     *
     * @param value value
     * @return 枚举（null 表示未知值）
     */
    public static WorkflowBizTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (WorkflowBizTypeEnum type : WorkflowBizTypeEnum.values()) {
            if (type.getValue().equals(value)) {
                return type;
            }
        }
        return null;
    }

    /**
     * 获取全部值数组
     */
    public static String[] getValues() {
        WorkflowBizTypeEnum[] types = WorkflowBizTypeEnum.values();
        String[] values = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            values[i] = types[i].getValue();
        }
        return values;
    }
}
