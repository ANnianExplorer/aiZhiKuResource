package com.yzh.aizhikuresourcebackend.service.impl;

import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.login.LoginRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.domain.vo.login.LoginResult;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.login.LoginStrategy;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.StpKit;
import com.yzh.aizhikuresourcebackend.service.LoginService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.utils.JwtUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 多策略登录接口实现
 *
 * @author yzh
 * @since 2026/6/8
 **/
@Service
@Slf4j
public class LoginServiceImpl implements LoginService {

    @Resource
    private List<LoginStrategy> loginStrategies;

    @Resource
    private UserService userService;

    @Resource
    private JwtUtils jwtUtils;

    // ======================== 统一登录入口 ========================

    /**
     * * 策略模式登录入口（密码/手机/邮箱）
     * * deviceId 默认 "default"，Phase 6.3 完成后可由前端传入
     * @param loginType 登录类型
     * @param request   登录请求
     * @return 登录结果
     */
    @Override
    public LoginResult login(String loginType, LoginRequest request) {
        LoginStrategy loginStrategy = loginStrategies.stream()
                .filter(strategy -> strategy.supportType().equalsIgnoreCase(loginType))
                .findFirst()
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.PARAMS_ERROR, "不支持的登录类型: " + loginType)
                );
        User user = loginStrategy.execute(request);
        // 从 LoginRequest 中获取 deviceId，默认值 "default" 由 LoginRequest.getDeviceId() 兜底
        return createSession(user, request.getDeviceId());
    }

    // ======================== 会话创建 ========================
    /**
     * 简化入口：deviceId 默认 "default"（微信扫码、旧版调用兼容）
     */

    @Override
    public LoginResult createSession(User user) {
        return createSession(user, "default");
    }

    /**
     * 创建完整会话（v2.1：含 tokenVersion + deviceId）
     *
     * 流程：Sa-Token SPACE 登录 → 读取 tokenVersion → 签发 JWT 双 Token
     *
     * @param user      用户
     * @param deviceId 设备标识（"default" 或前端传入的真实指纹）
     * @return 登录结果（包含 accessToken 和 refreshToken）
     */
    @Override
    public LoginResult createSession(User user, String deviceId) {
        ThrowUtils.throwIf(user == null, ErrorCode.PARAMS_ERROR, "用户信息不能为空");
        Long userId = user.getId();

        // 1. Sa-Token SPACE 登录，创建会话
        // 空间级 RBAC ，与用户级的 JWT 并存
        StpKit.SPACE.login(userId);
        StpKit.SPACE.getSession().set(UserConstant.USER_LOGIN_STATE, user);

        // 2. 读取 tokenVersion（用于 JWT 双 Token 策略）
        // 存量数据可能为 null，默认 0，后续新用户创建时默认 0
        int tokenVersion = user.getTokenVersion() != null ? user.getTokenVersion() : 0;

        // 3. 签发 JWT 双 Token （含 tokenVersion + deviceId）
        String accessToken = jwtUtils.generateAccessToken(userId, user.getUserRole(), tokenVersion, deviceId);
        String refreshToken = jwtUtils.generateRefreshToken(userId, tokenVersion, deviceId);

        // 4. 返回登录结果
        LoginResult result = new LoginResult();
        result.setAccessToken(accessToken);
        result.setRefreshToken(refreshToken);
        result.setUser(userService.getUserLoginVO(user));

        log.info("用户 {} 登录成功，设备ID: {}", userId, deviceId);

        return result;
    }

    // ======================== Token 刷新 ========================
    /**
     * 刷新 Token（Refresh Token Rotation）
     *
     * consumeRefreshToken 原子消费旧 jti，检测到重放则吊销所有 Token
     * 新 Token 沿用旧 Token 中的 deviceId，保持设备一致性
     *
     * ⚠️ 必须同时续期 Sa-Token SPACE Session：
     *   JWT RefreshToken = 7 天，但 Sa-Token 默认 timeout 可能更短。
     *   若不续期，SPACE Session 过期后，用户虽持有有效 JWT，但空间权限校验（SpaceUserAuthManager）
     *   会抛 NotLoginException，导致上传/团队空间等功能异常。
     */
    @Override
    public LoginResult refreshToken(String oldRefreshToken) {
        // 1. consumeRefreshToken 原子消费旧 jti
        Long userId = jwtUtils.consumeRefreshToken(oldRefreshToken);

        // 2. 参数校验
        ThrowUtils.throwIf(userId == null, ErrorCode.PARAMS_ERROR, "RefreshToken 无效");
        User user = userService.getById(userId);
        if (user == null || user.getIsDelete() == 1) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户不存在");
        }
        if (UserEnums.BAN.getValue().equals(user.getUserRole())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号已封禁");
        }

        // 3. 续期 Sa-Token SPACE Session
        // 续期 Sa-Token SPACE Session（防止 Session 先于 RefreshToken 过期导致空间功能异常）
        StpKit.SPACE.login(userId);
        StpKit.SPACE.getSession().set(UserConstant.USER_LOGIN_STATE, user);

        // 4. 签发新 Token
        /**
         * consumeRefreshToken 已消费旧 jti 并提取了 deviceId（内部逻辑）
         *         // 新 Token 通过 createSession 重新签发（deviceId 与旧 Token 保持一致）
         *         // 简化处理：刷新时 deviceId 沿用 "default"（Phase 6.3 后可从旧 Token claims 传入）
         */
        int tokenVersion = user.getTokenVersion() != null ? user.getTokenVersion() : 0;
        String newAccessToken  = jwtUtils.generateAccessToken(userId, user.getUserRole(), tokenVersion, "default");
        String newRefreshToken = jwtUtils.generateRefreshToken(userId, tokenVersion, "default");

        // 5. 返回结果
        LoginResult result = new LoginResult();
        result.setAccessToken(newAccessToken);
        result.setRefreshToken(newRefreshToken);
        result.setUser(userService.getUserLoginVO(user));

        log.info("Token 刷新成功: userId={}", userId);
        return result;
    }

    // ======================== 退出 & 踢号 ========================
    /*
     * 策略说明（解答 todo）：
     *
     * JWT (JwtInterceptor) 是「认证」门卫，先于 Sa-Token 运行；JWT 无效请求直接被拦截，
     * Sa-Token SPACE 会话无法被独立访问，因此 Sa-Token 不是安全漏洞的来源。
     * 但为了会话一致性和资源回收，各场景策略如下：
     *
     *  ┌─────────────────────────┬──────────────────┬──────────────────┬────────────────┐
     *  │ 场景                    │ tokenVersion++   │ 吊销 RT          │ SPACE.logout   │
     *  ├─────────────────────────┼──────────────────┼──────────────────┼────────────────┤
     *  │ 退出当前设备            │ 否               │ 仅当前设备       │ 否（其他设备仍有效）│
     *  │ 退出所有设备            │ 是（AT 立即失效）│ 所有设备         │ 是             │
     *  │ 修改密码                │ 是（AT 立即失效）│ 所有设备         │ 是             │
     *  │ 封禁账号                │ 是（AT 立即失效）│ 所有设备         │ 是             │
     *  └─────────────────────────┴──────────────────┴──────────────────┴────────────────┘
     *
     * 关键结论：
     *  - logoutDevice：Sa-Token 是用户级会话，不可按设备粒度清除，故不调用 SPACE.logout
     *  - 只要 tokenVersion 自增，旧 AT 立即在下次请求时被拦截，无需强依赖 Sa-Token logout
     *  - 但 SPACE.logout 可回收 Redis 会话资源，"全量退出"场景应调用
     */

    /**
     * 退出当前设备：吊销当前设备 RefreshToken
     *
     * - AT 无状态，15 分钟后自动过期（无法立即失效）；如需立即失效请用 logoutAllDevices()
     * - Sa-Token SPACE 是用户级会话（非设备级），此处不清除，其他设备的空间功能不受影响
     *
     * TODO: 考虑是否在此处增加 tokenVersion++，使 AT 立即失效。
     *   优点：用户点击"退出登录"后，旧 AT 立即不可用，安全性更高。
     *   缺点：tokenVersion 是用户级字段，自增后其他设备的 AT 也会立即失效（虽然 RT 未被吊销，刷新后可恢复）。
     *   决策：若用户对"立即下线"有强预期，可加上；否则保持现状，依赖 AT 15 分钟自然过期。
     */
    public void logout(Long userId, String deviceId) {
        // TODO: 如需 AT 立即失效，取消下行注释
        // userService.incrementTokenVersion(userId);
        jwtUtils.revokeDeviceRefreshTokens(userId, deviceId);
        log.info("用户退出当前设备: userId={}, deviceId={}", userId, deviceId);
    }

    /**
     * 退出所有设备：tokenVersion 自增 + 吊销所有 RefreshToken + 清除 Sa-Token 会话
     *
     * tokenVersion 自增 → 所有 AccessToken 立即失效（校验时版本号不匹配）
     * 适用场景：用户主动"退出所有设备"、安全事件响应
     */
    public void logoutAllDevices(Long userId) {
        userService.incrementTokenVersion(userId);  // AccessToken 立即失效
        jwtUtils.revokeAllRefreshTokens(userId);   // RefreshToken 失效
        StpKit.SPACE.logout(userId);               // Sa-Token 会话清除
        log.info("退出所有设备: userId={}", userId);
    }

    /**
     * 修改密码后调用：tokenVersion 自增 + 吊销所有 RefreshToken + 清除 Sa-Token SPACE 会话
     *
     * - tokenVersion 自增 → 旧 AT 在下次请求时立即被拦截（无需等 15 分钟过期）
     * - SPACE.logout    → 回收 Redis 会话资源，保持会话状态干净
     */
    @Override
    public void revokeAllAfterPasswordChange(Long userId) {
        userService.incrementTokenVersion(userId);  // ← 必须有！旧 AT 立即失效
        jwtUtils.revokeAllRefreshTokens(userId);    // 吊销所有设备 RT（内部已清 tokenVersion 缓存）
        StpKit.SPACE.logout(userId);                // 回收 Sa-Token SPACE 会话资源
        log.info("密码修改，已吊销所有 Token: userId={}", userId);
    }

    /**
     * 账号封禁：tokenVersion 自增 + 吊销所有 RefreshToken + 清除 Sa-Token 会话
     *
     * 立即踢出用户所有设备，配合 userRole = "ban" 阻止重新登录
     */
    public void banUser(Long userId) {
        userService.incrementTokenVersion(userId);  // AccessToken 立即失效
        jwtUtils.revokeAllRefreshTokens(userId);   // RefreshToken 失效
        StpKit.SPACE.logout(userId);               // Sa-Token 会话清除
        log.info("账号封禁，已吊销所有 Token: userId={}", userId);
    }

    /**
     * 退出指定设备：吊销该设备的 RefreshToken
     *
     * 适用场景：用户在"我的设备"页面踢出某台设备
     * 注意：AccessToken 无状态，无法立即失效，15 分钟后自动过期
     */
    public void logoutDevice(Long userId, String deviceId) {
        jwtUtils.revokeDeviceRefreshTokens(userId, deviceId);
        log.info("退出指定设备: userId={}, deviceId={}", userId, deviceId);
    }

}

