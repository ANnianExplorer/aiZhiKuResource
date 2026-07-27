package com.yzh.aizhikuresourcebackend.domain.enums.out;

import cn.hutool.core.util.ObjUtil;
import lombok.Getter;

/**
 * 文档审核状态枚举
 * @author yzh
 * @since 2026/7/19
 */
@Deprecated
@Getter
public enum DocumentReviewStatusEnum {
    REVIEWING("待审核", 0),
    PASS("通过", 1),
    REJECT("拒绝", 2);

    private final String text;
    private final int value;

    DocumentReviewStatusEnum(String text, int value) {
        this.text = text;  
        this.value = value;  
    }  
  
    /**  
     * 根据 value 获取枚举  
     */  
    public static DocumentReviewStatusEnum getEnumByValue(Integer value) {
        if (ObjUtil.isEmpty(value)) {
            return null;  
        }  
        for (DocumentReviewStatusEnum documentReviewStatusEnum : DocumentReviewStatusEnum.values()) {
            if (documentReviewStatusEnum.value == value) {
                return documentReviewStatusEnum;
            }  
        }  
        return null;  
    }  
}