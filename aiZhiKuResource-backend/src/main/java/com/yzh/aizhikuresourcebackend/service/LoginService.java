package com.yzh.aizhikuresourcebackend.service;

import com.yzh.aizhikuresourcebackend.domain.dto.login.LoginRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.login.LoginResult;

/**
 * 多策略登录接口
 *
 * @author yzh
 * @since 2026/6/8
 **/
public interface LoginService {

    /**
     * 多策略登录
     *
     * @param loginType 登录类型
     * @param request   登录请求
     * @return 登录结果
     */
    LoginResult login(String loginType, LoginRequest request);

    /**
     * 退出当前设备（按 deviceId 精准吊销该设备的 RefreshToken）
     *
     * @param userId   用户id
     * @param deviceId 设备标识
     */
    void logout(Long userId, String deviceId);

    /**
     * 刷新令牌
     *
     * @param oldRefreshToken 旧刷新令牌
     * @return 新的登录结果
     */
    LoginResult refreshToken(String oldRefreshToken);

    /**
     * 创建会话
     *
     * @param user 用户信息
     * @return 登录结果
     */
    LoginResult createSession(User user);

    /**
     * 创建会话
     *
     * @param user      用户信息
     * @param deviceId 设备id
     * @return 登录结果
     */
    LoginResult createSession(User user, String deviceId);

    /**
     * 清理用户所有在线会话（吊销全部 RefreshToken + 退出 Sa-Token SPACE 会话）
     * 适用于调用方已在 DB 条件更新中同步递增 tokenVersion 的场景（如改密、管理员改角色）
     *
     * @param userId 用户id
     */
    void clearSessions(Long userId);

    /**
     * 修改密码后独立吊销所有会话（自增 tokenVersion + 吊销全部 RefreshToken + 清除 Sa-Token SPACE 会话）
     *
     * @param userId 用户id
     */
    void revokeAllAfterPasswordChange(Long userId);
}
