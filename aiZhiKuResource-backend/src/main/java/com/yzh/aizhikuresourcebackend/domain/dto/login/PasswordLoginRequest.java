package com.yzh.aizhikuresourcebackend.domain.dto.login;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 密码登录请求
 *
 * @author yzh
 * @since 2026/6/8
 **/
@Data
@EqualsAndHashCode(callSuper = true)
public class PasswordLoginRequest extends LoginRequest implements Serializable {
    /**
     * 账号
     */
    private String userAccount;

    /**
     * 密码
     */
    private String userPassword;

    /**
     * 图形验证码 Key
     */
    private String captchaKey;   // 图形验证码 Key

    /**
     * 图形验证码输入值
     */
    private String captchaCode;  // 图形验证码输入值


    private static final long serialVersionUID = 1L;

    @Override
    public String getLoginType() { return "password"; }
}