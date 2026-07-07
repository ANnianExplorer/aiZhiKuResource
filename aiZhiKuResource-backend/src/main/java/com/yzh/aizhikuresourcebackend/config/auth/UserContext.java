package com.yzh.aizhikuresourcebackend.config.auth;

import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;

/**
 * 线程级用户上下文
 * 比 request.getAttribute 更简洁，避免 HttpServletRequest 侵入业务层
 *
 * @author yzh
 * @since 2026/6/1
 */
public class UserContext {

    private static final ThreadLocal<UserContextDTO> HOLDER = new ThreadLocal<>();

    /**
     * 设置用户上下文
     *
     * @param userId 用户id
     * @param userRole 用户角色
     */
    public static void set(Long userId, String userRole) {
        HOLDER.set(new UserContextDTO(userId, userRole));
    }

    /**
     * 获取用户id
     *
     * @return 用户id
     */
    public static Long getUserId() {
        UserContextDTO ctx = HOLDER.get();
        if (ctx == null || ctx.getUserId() == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        return ctx.getUserId();
    }

    /**
     * 获取用户角色
     *
     * @return 用户角色
     */
    public static String getUserRole() {
        UserContextDTO ctx = HOLDER.get();
        if (ctx == null || ctx.getUserRole() == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        return ctx.getUserRole();
    }

    /**
     * 获取用户上下文
     *
     * @return 用户上下文
     */
    public static UserContextDTO getOrNull() {
        return HOLDER.get();
    }

    /**
     * 清除用户上下文
     */
    public static void clear() {
        HOLDER.remove();
    }

    /**
     * 获取用户 ID（未登录返回 null）
     * 用于游客可访问的接口：如公开文档详情，登录用户展示"已收藏"标记，游客展示原状
     */
    public static Long getUserIdOrNull() {
        UserContextDTO ctx = HOLDER.get();
        return ctx == null ? null : ctx.getUserId();
    }
}
