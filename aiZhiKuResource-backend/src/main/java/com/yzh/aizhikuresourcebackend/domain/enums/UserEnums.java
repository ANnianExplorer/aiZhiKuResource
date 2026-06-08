package com.yzh.aizhikuresourcebackend.domain.enums;

import cn.hutool.core.util.ObjUtil;
import lombok.Getter;

/**
 * 用户身份枚举类
 *
 * @author yzh
 * @since 2026/4/12
 **/
@Getter
public enum UserEnums {

    USER("用户", "user"),
    ADMIN("管理员", "admin"),
    BAN("封禁", "ban");           // ← 新增，封禁用户无法登录

    private final String text;
    private final String value;

    UserEnums(String text, String value) {
        this.text = text;
        this.value = value;
    }

    // 创建方法便于在获取枚举对象时使用
    public static UserEnums getByValue(String value) {
        if (ObjUtil.isEmpty(value)) {
            return null;
        }
        for (UserEnums userEnums : UserEnums.values()) {
            if (userEnums.value.equals(value)) {
                return userEnums;
            }
        }
        return null;
    }

}
