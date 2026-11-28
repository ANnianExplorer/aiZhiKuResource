package com.yzh.aizhikuresourcebackend.config.auth;

import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.StpKit;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.utils.JwtUtils;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * JWT 拦截器
 *
 * **SPACE Session 自动恢复机制**（最终方案）
 *
 * 问题：JWT AccessToken 有效期 15 分钟；Sa-Token SPACE Session 有效期 7 天。
 * 虽然 `refreshToken()` 在每次刷新时会续期 Session，但两者仍可能在极端情况下不同步（如长时间不操作、Redis 重启等）。
 *
 * 解决思路：**JWT 有效 = 用户身份合法**。在 JwtInterceptor 中检测到 SPACE Session 不存在时，
 * 立即用当前已验证的 userId 重建 Session，对用户**完全透明，无需重试**。
 *
 * 性能：`userService.getById()` 在 `JwtUtils.parseAccessToken()` 内部已执行一次（tokenVersion 校验），
 * 若加 Caffeine 缓存，重建 Session 的额外开销几乎为零。
 *
 * @author yzh
 * @since 2026/6/1
 **/
@Component
@Slf4j
public class JwtInterceptor implements HandlerInterceptor {

    @Resource
    private JwtUtils jwtUtils;

    @Resource
    private UserService userService;

    /**
     * 请求处理之前执行， 验证 JWT 的有效性，解析 JWT 获取用户信息，并将用户信息存储在 UserContext 中，以便后续业务层使用。
     *
     * @param request  请求
     * @param response 响应
     * @param handler  处理器
     * @return true 表示继续执行，false 表示拦截
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {

        // 1. 预检请求，浏览器会发一个 OPTIONS 请求来预检 CORS 请求，如果是预检请求，直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true; // 预检请求直接放行

        // 2. 获取 JWT，通常在请求头的 Authorization
        String authHeader = request.getHeader("Authorization");// 获取请求头中的 Authorization 字段，通常是 "Bearer <token>" 的格式
        // 判断 Authorization 字段是否为空或者不符合格式
        if (!StringUtils.hasText(authHeader) || !authHeader.startsWith("Bearer ")) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }

        // 3. 解析 JWT，获取用户信息
        String token = authHeader.substring(7);// 去掉 "Bearer " 前缀，获取纯粹的 JWT
        Claims claims;
        try {
            claims = jwtUtils.parseAccessToken(token);// 解析 JWT，如果解析失败会抛出异常
        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "访问令牌已过期");
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "无效的访问令牌");
        }

        Long userId = Long.parseLong(claims.getSubject());// 获取 JWT 中的用户 ID，通常存储在 subject 字段中，如果解析失败会抛出异常
        String userRole = claims.get("role", String.class);// 获取 JWT 中的用户角色，通常存储在 role 字段中，如果解析失败会抛出异常

        // 4. 透传设备 ID 与新鲜凭证登录标记至 request 属性（供单设备登出与未设密用户首次设密校验）
        request.setAttribute("loginDeviceId", claims.get("deviceId", String.class));
        request.setAttribute("freshCredentialLogin", Boolean.TRUE.equals(claims.get("freshCredentialLogin", Boolean.class)));
        // 设置线程级用户上下文（业务层直接使用 UserContext.getUserId() 获取当前用户 ID）
        UserContext.set(userId, userRole);


        // ── SPACE Session 自动恢复 ─────────────────────────────────────────
        // JWT 校验已通过 = 用户身份合法，若 SPACE Session 意外过期则透明重建
        // isLogin(userId) 返回 false 时：session 已过期或从未创建
        if (!StpKit.SPACE.isLogin(userId)) {
            User user = userService.getById(userId);
            if (user != null && !UserEnums.BAN.getValue().equals(user.getUserRole())) {
                StpKit.SPACE.login(userId);
                StpKit.SPACE.getSession().set(UserConstant.USER_LOGIN_STATE, user);
                log.debug("SPACE Session 自动恢复: userId={}", userId);
            }
        }
        // ─────────────────────────────────────────────────────────────────

        return true;
    }

    /**
     * 请求处理完成之后执行，清理线程级用户上下文
     *
     * @param request  请求
     * @param response 响应
     * @param handler  处理器
     * @param ex       异常
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 移除线程级用户上下文
        // 必须清除 ThreadLocal，否则可能会导致内存泄漏，防止线程池复用导致的上下文污染
        UserContext.clear();
    }
}
