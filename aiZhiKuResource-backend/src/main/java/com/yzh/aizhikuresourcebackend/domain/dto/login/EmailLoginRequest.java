package com.yzh.aizhikuresourcebackend.domain.dto.login;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 邮箱 登录请求
 *
 * @author yzh
 * @since 2026/6/8
 **/
@Data
@EqualsAndHashCode(callSuper = true)
public class EmailLoginRequest extends LoginRequest implements Serializable {

    /**
     * 邮箱
     */
    private String email;

    /**
     * 验证码
     */
    private String verifyCode;

    @Override
    public String getLoginType() { return "email"; }

    private static final long serialVersionUID = 1L;
}