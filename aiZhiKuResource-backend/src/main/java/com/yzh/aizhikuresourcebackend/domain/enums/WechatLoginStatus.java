package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.Getter;

/**
 * 微信扫码登录状态枚举
 * 前后端统一使用，避免魔法字符串
 *
 * @author yzh
 * @since 2026/6/20
 */
@Getter
public enum WechatLoginStatus {

    WAITING("waiting", "等待扫码"),
    SCANNED("scanned", "已扫码"),
    DONE("done", "登录成功"),
    EXPIRED("expired", "二维码过期");

    private final String value;
    private final String text;

    WechatLoginStatus(String value, String text) {
        this.value = value;
        this.text = text;
    }

    public static WechatLoginStatus getValue(String value) {
        if (value == null) {
            return null;
        }
        for (WechatLoginStatus status : WechatLoginStatus.values()) {
            if (status.value.equals(value)) {
                return status;
            }
        }
        return null;
    }
}