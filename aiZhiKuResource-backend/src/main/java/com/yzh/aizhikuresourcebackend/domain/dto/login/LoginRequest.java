package com.yzh.aizhikuresourcebackend.domain.dto.login;

import lombok.Data;

import java.io.Serializable;

/**
 * 登录请求抽象类
 *
 * @author yzh
 * @since 2026/6/8
 **/
@Data
public abstract class LoginRequest implements Serializable {

    /**
     * 设备标识（前端传入，默认 "default"）
     */
    private String deviceId;

    /**
     * 获取登录类型
     *
     * @return string 登录类型
     */
    public abstract String getLoginType();

    /**
     * 获取设备标识，如果为空则返回默认值
     */
    public String getDeviceId() {
        return (deviceId == null || deviceId.isEmpty()) ?
                "default" : deviceId;
    }


    private static final long serialVersionUID = 1L;
}