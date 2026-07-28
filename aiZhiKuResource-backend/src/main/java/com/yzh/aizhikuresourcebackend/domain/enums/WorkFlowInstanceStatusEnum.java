package com.yzh.aizhikuresourcebackend.domain.enums;

import cn.hutool.core.util.ObjUtil;
import lombok.Getter;

/**
 * 工作流 审核类型 枚举
 *
 * @author yzh
 * @since 2026/7/27
 */
@Getter
public enum WorkFlowInstanceStatusEnum {
    PENDING("待审核", "pending"),
    APPROVED("已通过", "approved"),
    REJECTED("已拒绝", "rejected"),
    CANCELED("已取消", "canceled");

    private final String text;
    private final String value;

    WorkFlowInstanceStatusEnum(String text, String value) {
        this.text = text;
        this.value = value;
    }

    /**
     * 根据 value 获取枚举
     */
    public static WorkFlowInstanceStatusEnum getEnumByValue(String value) {
        if (ObjUtil.isEmpty(value)) {
            return null;
        }
        for (WorkFlowInstanceStatusEnum workFlowInstanceStatusEnum : WorkFlowInstanceStatusEnum.values()) {
            if (workFlowInstanceStatusEnum.value.equals(value)) {
                return workFlowInstanceStatusEnum;
            }
        }
        return null;
    }

}