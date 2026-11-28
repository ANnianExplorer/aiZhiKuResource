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
     * 策略模式统一登录入口（密码 / 手机 / 邮箱）
     *
     * @param loginType 登录类型
     * @param request   登录请求（未传或为 "default" 的 deviceId 将在 createSession 中分配独立 UUID）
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
        // 传入前端 deviceId（若为空或 "default"，createSession 会生成独立 UUID 做多设备隔离）
        return createSession(user, request.getDeviceId());
    }

    // ======================== 会话创建 ========================
    /**
     * 简化入口：未指定 deviceId（如微信扫码登录），内部自动分配独立 UUID
     */

    @Override
    public LoginResult createSession(User user) {
        return createSession(user, "default");
    }

    /**
     * 创建完整会话（含多设备 UUID 隔离 + tokenVersion + credentialLogin/freshCredentialLogin）
     *
     * 流程：封禁校验 → 分配独立 deviceId → Sa-Token SPACE 登录 → 签发 JWT 双 Token
     *
     * @param user     用户
     * @param deviceId 设备标识（为空或 "default" 时自动生成 UUID）
     * @return 登录结果（包含 accessToken 和 refreshToken）
     */
    @Override
    public LoginResult createSession(User user, String deviceId) {
        ThrowUtils.throwIf(user == null, ErrorCode.PARAMS_ERROR, "用户信息不能为空");
        ThrowUtils.throwIf(UserEnums.BAN.getValue().equals(user.getUserRole()), ErrorCode.NO_AUTH_ERROR);
        if (deviceId == null || "default".equals(deviceId)) {
            deviceId = java.util.UUID.randomUUID().toString();
        }
        Long userId = user.getId();

        // 1. Sa-Token SPACE 登录，创建会话（空间级 RBAC，与用户级 JWT 并存）
        StpKit.SPACE.login(userId);
        StpKit.SPACE.getSession().set(UserConstant.USER_LOGIN_STATE, user);

        // 2. 读取 tokenVersion（存量数据可能为 null，默认 0）
        int tokenVersion = user.getTokenVersion() != null ? user.getTokenVersion() : 0;

        // 3. 签发 JWT 双 Token：未设密账号通过绑定凭证登录时，首张 AT 标记 credentialLogin=true 且 freshCredentialLogin=true
        boolean credentialLogin = Integer.valueOf(1).equals(user.getNeedResetPassword());
        String accessToken = jwtUtils.generateAccessToken(userId, user.getUserRole(), tokenVersion, deviceId, credentialLogin, credentialLogin);
        String refreshToken = jwtUtils.generateRefreshToken(userId, tokenVersion, deviceId, credentialLogin);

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
     * 1. consumeRefreshToken 原子消费旧 jti；若已消费或撤销，仅精准吊销当前异常设备；
     * 2. 强校验旧 RT 的 tokenVersion 与 DB 一致，防止旧版本 RT 换出新版本令牌；
     * 3. 沿用旧 RT 的 deviceId 与 credentialLogin，但新 AT 的 freshCredentialLogin 强制置为 false（静默刷新不可用于首次设密）；
     * 4. 同步续期 Sa-Token SPACE Session，防止空间会话先于 7 天 RT 过期。
     */
    @Override
    public LoginResult refreshToken(String oldRefreshToken) {
        // 1. consumeRefreshToken 原子消费旧 jti 并返回完整 Claims
        var claims = jwtUtils.consumeRefreshToken(oldRefreshToken);
        Long userId = Long.valueOf(claims.getSubject());

        // 2. 校验用户存在性、封禁状态、tokenVersion 及未设密策略
        ThrowUtils.throwIf(userId == null, ErrorCode.PARAMS_ERROR, "RefreshToken 无效");
        User user = userService.getById(userId);
        if (user == null || user.getIsDelete() == 1) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户不存在");
        }
        if (UserEnums.BAN.getValue().equals(user.getUserRole())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号已封禁");
        }

        int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        boolean credentialLogin = Boolean.TRUE.equals(claims.get("credentialLogin", Boolean.class));
        ThrowUtils.throwIf(!java.util.Objects.equals(claims.get("tokenVersion", Integer.class), tokenVersion)
                || (Integer.valueOf(1).equals(user.getNeedResetPassword()) && !credentialLogin),
                ErrorCode.NOT_LOGIN_ERROR, "请重新登录");

        // 3. 续期 Sa-Token SPACE Session（与 7 天 RefreshToken 生命周期对齐）
        StpKit.SPACE.login(userId);
        StpKit.SPACE.getSession().set(UserConstant.USER_LOGIN_STATE, user);

        // 4. 透传原 deviceId 与 credentialLogin 签发新双 Token（刷新产生的 AT 强制 freshCredentialLogin=false）
        String deviceId = java.util.Objects.toString(claims.get("deviceId"), "default");
        String newAccessToken  = jwtUtils.generateAccessToken(userId, user.getUserRole(), tokenVersion, deviceId, credentialLogin, false);
        String newRefreshToken = jwtUtils.generateRefreshToken(userId, tokenVersion, deviceId, credentialLogin);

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
     * 清理用户所有在线会话（不修改 DB tokenVersion）
     *
     * 适用场景：调用方已在单条 CAS SQL 中顺带递增 tokenVersion（如 UserController 改密、AdminUserController 改角色），
     * 此处仅负责回收 Redis 中的全部 RT 与 Sa-Token SPACE 会话。
     */
    @Override
    public void clearSessions(Long userId) {
        jwtUtils.revokeAllRefreshTokens(userId);
        StpKit.SPACE.logout(userId);
    }

    /**
     * 独立触发全端吊销：tokenVersion 自增 + 吊销所有 RefreshToken + 清除 Sa-Token SPACE 会话
     *
     * - tokenVersion 自增 → 旧 AT 在下次实时核验时立即被拦截（无需等 15 分钟过期）
     * - SPACE.logout    → 回收 Redis 会话资源，保持会话状态干净
     */
    @Override
    public void revokeAllAfterPasswordChange(Long userId) {
        userService.incrementTokenVersion(userId);  // 旧 AT 立即失效
        jwtUtils.revokeAllRefreshTokens(userId);    // 吊销所有设备 RT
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

