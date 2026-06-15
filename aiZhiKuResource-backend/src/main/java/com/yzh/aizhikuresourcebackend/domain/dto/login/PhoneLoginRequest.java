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

    /**
     * 是否确认注册新账号（凭证不存在时的选择）
     * true  = 用户主动选择注册新账号
     * false = 仅查询，凭证不存在时返回 40301 让前端决策
     */
    private boolean confirmRegister = false;

    private static final long serialVersionUID = 1L;

    @Override
    public String getLoginType() { return "phone"; }
}
