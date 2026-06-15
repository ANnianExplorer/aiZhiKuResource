package com.yzh.aizhikuresourcebackend.domain.dto.login;

import lombok.Data;

import java.io.Serializable;

/**
 * 手机号绑定请求
 *
 * @author yzh
 * @since 2026/6/15
 **/
@Data
public class PhoneBindRequest implements Serializable {

    /**
     * 手机号
     */
    private String phone;

    /**
     * 验证码
     */
    private String verifyCode;

    private static final long serialVersionUID = 1L;

    public String bindType() { return "phone"; }
}
