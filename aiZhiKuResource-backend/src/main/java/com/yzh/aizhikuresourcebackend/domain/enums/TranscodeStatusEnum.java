package com.yzh.aizhikuresourcebackend.domain.enums;

import cn.hutool.core.util.ObjUtil;
import lombok.Getter;

/**
 * 转码状态枚举-视频上传
 *
 * @author yzh
 * @since 2026/7/21
 **/
@Getter
public enum TranscodeStatusEnum {

    PENDING("pending", "等待转码"),
    PROCESSING("processing", "转码中"),
    COMPLETED("completed", "转码成功"),
    FAILED("failed", "转码失败");

    private final String value;
    private final String text;

    TranscodeStatusEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 获取枚举值
     *
     * @return 枚举值
     */
    public static TranscodeStatusEnum getEnumByValue(String value) {
        if (ObjUtil.isEmpty(value)) {
            return null;
        }
        for (TranscodeStatusEnum transcodeStatusEnum : TranscodeStatusEnum.values()) {
            if (transcodeStatusEnum.value.equals(value)) {
                return transcodeStatusEnum;
            }
        }
        return null;
    }
}
