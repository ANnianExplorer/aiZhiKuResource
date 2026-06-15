package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.Getter;

/**
 * 登录凭证枚举
 *
 * @author yzh
 * @since 2026/6/15
 **/
@Getter
public enum LoginOauthType {

    EMAIL("邮箱", "email"),
    PHONE("手机号", "phone"),
    WX("微信", "wechat_mp");

    private final String text;
    private final String value;

    LoginOauthType(String text, String value) {
        this.text = text;
        this.value = value;
    }

    /**
     * 创建方法便于在获取枚举对象时使用
     *
     * @param value 值
     * @return 枚举对象
     */
    public static LoginOauthType getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (LoginOauthType type : LoginOauthType.values()) {
            if (type.value.equals(value)) {
                return type;
            }
        }
        return null;
    }
}
