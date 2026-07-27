package com.yzh.aizhikuresourcebackend.domain.enums.out;

import cn.hutool.core.util.ObjUtil;
import lombok.Getter;

/**
 * 视频审核状态枚举
 * @author yzh
 * @since 2026/7/21
 */
@Getter
@Deprecated
public enum VideoReviewStatusEnum {
    REVIEWING("待审核", 0),
    PASS("通过", 1),
    REJECT("拒绝", 2);

    private final String text;
    private final int value;

    VideoReviewStatusEnum(String text, int value) {
        this.text = text;  
        this.value = value;  
    }  
  
    /**  
     * 根据 value 获取枚举  
     */  
    public static VideoReviewStatusEnum getEnumByValue(Integer value) {
        if (ObjUtil.isNull(value)) {
            return null;  
        }  
        for (VideoReviewStatusEnum videoReviewStatusEnum : VideoReviewStatusEnum.values()) {
            if (videoReviewStatusEnum.value == value) {
                return videoReviewStatusEnum;
            }  
        }  
        return null;  
    }  
}