package com.yzh.aizhikuresourcebackend.domain.dto.login;

import lombok.Data;

import java.io.Serializable;

/**
 * 邮箱绑定请求
 *
 * @author yzh
 * @since 2026/6/15
 **/
@Data
public class EmailBindRequest implements Serializable {

    /**
     * 邮箱
     */
    private String email;

    /**
     * 验证码
     */
    private String verifyCode;

    private static final long serialVersionUID = 1L;

    public String bindType() { return "email"; }
}
