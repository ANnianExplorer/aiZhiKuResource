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
public enum WorkFlowReviewTypeEnum {
    DIRECT_ADMIN_REVIEW("管理员直接审核", "direct_admin_review"),
    TEAM_SHARED_REVIEW("团队分享审核", "team_shared_review"),
    CROSS_SPACE_SHARE_REVIEW("跨空间分享审核", "cross_space_share_review");

    private final String text;
    private final String value;

    WorkFlowReviewTypeEnum(String text, String value) {
        this.text = text;
        this.value = value;
    }

    /**
     * 根据 value 获取枚举
     */
    public static WorkFlowReviewTypeEnum getEnumByValue(String value) {
        if (ObjUtil.isEmpty(value)) {
            return null;
        }
        for (WorkFlowReviewTypeEnum workFlowReviewTypeEnum : WorkFlowReviewTypeEnum.values()) {
            if (workFlowReviewTypeEnum.value.equals(value)) {
                return workFlowReviewTypeEnum;
            }
        }
        return null;
    }
}