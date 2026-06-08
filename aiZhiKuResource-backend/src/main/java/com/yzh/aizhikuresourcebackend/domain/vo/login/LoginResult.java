package com.yzh.aizhikuresourcebackend.domain.vo.login;

import com.yzh.aizhikuresourcebackend.domain.vo.user.UserLoginVO;
import lombok.Data;

import java.io.Serializable;

@Data
public class LoginResult implements Serializable {
    /**
     * 访问令牌（前端存 localStorage / memory）
     **/
    private String accessToken;

    /**
     * 刷新令牌（由后端写入 HttpOnly Cookie，前端无需处理）
     **/
    private String refreshToken;

    /**
     * 当前登录用户信息
     **/
    private UserLoginVO user;

    /**
     * 扫码状态（微信扫码轮询用：waiting / expired）
     **/
    private String status;

    private static final long serialVersionUID = 1L;
}