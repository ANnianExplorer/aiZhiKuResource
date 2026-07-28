package com.yzh.aizhikuresourcebackend.domain.enums;

import cn.hutool.core.util.ObjUtil;
import lombok.Getter;

/**
 * 工作流 审核 动作 枚举
 *
 * @author yzh
 * @since 2026/7/27
 */
@Getter
public enum WorkFlowActionTypeEnum {
    APPROVE("通过", "approve"),
    REJECT("拒绝", "reject");

    private final String text;
    private final String value;

    WorkFlowActionTypeEnum(String text, String value) {
        this.text = text;
        this.value = value;
    }

    /**
     * 根据 value 获取枚举
     */
    public static WorkFlowActionTypeEnum getEnumByValue(String value) {
        if (ObjUtil.isEmpty(value)) {
            return null;
        }
        for (WorkFlowActionTypeEnum workFlowActionTypeEnum : WorkFlowActionTypeEnum.values()) {
            if (workFlowActionTypeEnum.value.equals(value)) {
                return workFlowActionTypeEnum;
            }
        }
        return null;
    }
}