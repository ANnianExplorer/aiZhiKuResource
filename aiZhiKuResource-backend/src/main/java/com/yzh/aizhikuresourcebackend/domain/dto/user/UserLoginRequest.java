package com.yzh.aizhikuresourcebackend.domain.dto.user;

import lombok.Data;

import java.io.Serializable;

/**
 * 用户登录请求封装
 *
 * @author yzh
 * @since 2026/4/12
 **/
@Data
public class UserLoginRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 用户账号
     */
    private String userAccount;

    /**
     * 用户密码
     */
    private String userPassword;



}
