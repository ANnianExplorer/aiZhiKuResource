package com.yzh.aizhikuresourcebackend.domain.dto.login;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 手机号登录请求
 *
 * @author yzh
 * @since 2026/6/8
 **/
@Data
@EqualsAndHashCode(callSuper = true)
public class PhoneLoginRequest extends LoginRequest implements Serializable {
    /**
     * 手机号
     */
    private String phone;

    /**
     * 验证码
     */
    private String verifyCode;

    private static final long serialVersionUID = 1L;

    @Override
    public String getLoginType() { return "phone"; }
}
