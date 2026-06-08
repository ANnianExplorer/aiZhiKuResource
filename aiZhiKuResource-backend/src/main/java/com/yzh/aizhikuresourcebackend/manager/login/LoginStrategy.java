package com.yzh.aizhikuresourcebackend.manager.login;

import com.yzh.aizhikuresourcebackend.domain.dto.login.LoginRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;

/**
 * 登录策略接口
 *
 * @author yzh
 * @since 2026/6/8
 **/
public interface LoginStrategy {
    /**
     * 执行登录/自动注册，返回已验证的用户实体
     */
    User execute(LoginRequest request);

    /**
     * 获取支持的登录类型
     */
    String supportType();
}