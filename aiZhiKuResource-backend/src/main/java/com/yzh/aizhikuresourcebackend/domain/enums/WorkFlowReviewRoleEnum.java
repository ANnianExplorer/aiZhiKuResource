package com.yzh.aizhikuresourcebackend.domain.enums;

import cn.hutool.core.util.ObjUtil;
import lombok.Getter;

/**
 * 工作流 审核 角色 枚举
 *
 * @author yzh
 * @since 2026/7/27
 */
@Getter
public enum WorkFlowReviewRoleEnum {
    SYSTEM_ADMIN("系统管理员", "system_admin"),
    SPACE_ADMIN("团队空间管理员", "space_admin"),
    /**
     * 占位值，不对应任何合法配置。
     * 仅用于 approverType 为空/未知/脏数据时兜底走 switch 的 default 分支，
     * 保证"未知类型 = 拒绝"（fail-closed），而不是被跳过导致"未知类型 = 放行"（fail-open）。
     */
    UNKNOWN("未知（非法配置）", "__unknown__");

    private final String text;
    private final String value;

    WorkFlowReviewRoleEnum(String text, String value) {
        this.text = text;
        this.value = value;
    }

    /**
     * 根据 value 获取枚举
     */
    public static WorkFlowReviewRoleEnum getEnumByValue(String value) {
        if (ObjUtil.isEmpty(value)) {
            return null;
        }
        for (WorkFlowReviewRoleEnum workFlowReviewRoleEnum : WorkFlowReviewRoleEnum.values()) {
            if (workFlowReviewRoleEnum.value.equals(value)) {
                return workFlowReviewRoleEnum;
            }
        }
        return null;
    }
}