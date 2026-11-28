package com.yzh.aizhikuresourcebackend.manager.login;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yzh.aizhikuresourcebackend.domain.dto.login.LoginRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.login.PasswordLoginRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.CaptchaService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;

import java.util.Date;

/**
 * 密码登录策略
 *
 * @author yzh
 * @since 2026/6/8
 **/
@Component
@Slf4j
public class PasswordLoginStrategy implements LoginStrategy {

    @Resource
    private UserService userService;

    @Resource
    private CaptchaService captchaService;

    // 定义常量
    // 最大允许失败次数
    private static final int MAX_FAILED_COUNT = 5;
    // 锁定时间（秒）
    private static final int LOCK_MINUTES = 15; // 锁定时间（15分钟）

    /**
     * 登录处理
     *
     * @param request  登录请求
     * @return  用户
     */
    @Override
    public User execute(LoginRequest request) {
        // 1. 获取参数
        PasswordLoginRequest req = (PasswordLoginRequest) request; // 强转

        // 2. 校验验证码
        // 查数据库之前，验证码校验，防止暴力破解密码
        captchaService.verifyCaptcha(req.getCaptchaKey(), req.getCaptchaCode());

        // 3. 校验参数
        String userAccount = req.getUserAccount();
        String userPassword = req.getUserPassword();
        if (StrUtil.isBlank(userAccount) || StrUtil.isBlank(userPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号或密码不能为空");
        }
        // 4. 数据库查询用户
        LambdaQueryWrapper<User> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(User::getUserAccount, userAccount);
        User user = userService.getOne(queryWrapper);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "用户不存在");
        }
        // 5. 用户账号状态检查
        checkAccountLock(user); // 账号锁定检查
        ThrowUtils.throwIf(Integer.valueOf(1).equals(user.getNeedResetPassword()), ErrorCode.PARAMS_ERROR, "请使用已绑定的登录方式登录并设置密码");
        checkBanStatus(user);  // 账号封禁检查

        // 6. 密码校验 （兼容旧 MD5 和 BCrypt）
        if (!verifyPassword(userPassword, user.getUserPassword())) {
            // 如果密码不匹配，则判断是否达到最大失败次数，如果达到则锁定账号
            handleLoginFail(user);
            int remaining = MAX_FAILED_COUNT - user.getLoginFailCount() - 1; // 剩余失败次数
            String message = remaining > 0
                    ? "，还可尝试 " + remaining + " 次"
                    : "，账号已被锁定 " + LOCK_MINUTES + " 分钟";
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "密码错误" + message);
        }

        // 7. 登录成功，重置失败次数和锁定时间
        resetLoginFail(user);

        // 8. 静默升级密码，如果是 旧 MD5 格式，升级为 BCrypt 格式
        if (isOldMd5Format(user.getUserPassword())) {
            User update = new User();
            update.setId(user.getId());
            update.setUserPassword(BCrypt.hashpw(userPassword, BCrypt.gensalt())); // 使用 BCrypt 加密新密码
            userService.updateById(update);
            user.setUserPassword(update.getUserPassword()); // 更新用户对象中的密码为新的 BCrypt 密码
        }

        // 9. 返回用户
        return user;
    }

    @Override
    public String supportType() {
        return "password";
    }
    /**
     * 密码校验，兼容 BCrypt 和旧 MD5（yzh 前缀盐）
     * @param rawPassword  用户输入的原始密码
     * @param storedPassword 数据库中存储的密码（可能是 BCrypt 或旧 MD5）
     * @return true：密码匹配，false：密码不匹配
     * 逻辑说明：
     * 1. 首先检查 storedPassword 是否以 BCrypt 的标识符开头（$2a$ 或 $2b$），如果是，则使用 BCrypt 进行校验。
     * 2. 如果不是 BCrypt 格式，则认为是 旧 MD5 格式，使用盐值 "yzh" 对 rawPassword 进行 MD5 加密后与 storedPassword 进行比较。
     * 3. 这种设计允许系统在不强制用户立即更新密码的情况下，逐步迁移到更安全的 BCrypt 加密方式。用户在下次登录时，如果密码是旧 MD5 格式且校验成功，可以在登录成功后将密码升级为 BCrypt 格式。
     * 4. 这种兼容性设计提高了用户体验，避免了强制用户在短时间内更新密码可能带来的不便，同时也增强了系统的安全性。
     */
    private boolean verifyPassword(String rawPassword, String storedPassword) {
        if (storedPassword.startsWith("$2a$") || storedPassword.startsWith("$2b$")) {
            return BCrypt.checkpw(rawPassword, storedPassword);
        }
        // 兼容旧 MD5（盐值 "yzh"）
        String md5Hash = DigestUtils.md5DigestAsHex(("yzh" + rawPassword).getBytes());
        return md5Hash.equals(storedPassword);
    }

    /**
     * 判断密码格式是否为旧 MD5 格式
     *
     * @param password  密码
     * @return  true：旧 MD5 格式，false：非旧 MD5 格式
     */
    private boolean isOldMd5Format(String password) {
        return !password.startsWith("$2a$") && !password.startsWith("$2b$");
    }

    /**
     * 账号封禁检查
     *
     * @param user  用户
     */
    private void checkBanStatus(User user) {
        if (UserEnums.BAN.getValue().equals(user.getUserRole())) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "账号已被封禁，请联系管理员");
        }
    }
    /**
     * 账号锁定检查
     *
     * @param user  用户
     */
    private void checkAccountLock(User user) {
        if (user.getLockUntil() != null && user.getLockUntil().after(new Date())) {
            long remainSeconds = (user.getLockUntil().getTime() - System.currentTimeMillis()) / 1000;
            throw new BusinessException(
                    ErrorCode.OPERATION_ERROR,
                    "账号已锁定，请 " + (remainSeconds / 60 + 1) + " 分钟后再试"
            );
        }
    }

    /**
     * 处理登录失败
     * // todo 考虑使用 Redis 存储登录失败次数，并设置过期时间，防止用户攻击
     * @param user  用户
     */
    private void handleLoginFail(User user) {
        User newUser = new User();
        newUser.setId(user.getId());
        int loginFailCount = user.getLoginFailCount() + 1;
        newUser.setLoginFailCount(loginFailCount);
        if (loginFailCount >= MAX_FAILED_COUNT) {
            // 锁定账号
            Date lockUntil = new Date(System.currentTimeMillis() + (long) LOCK_MINUTES * 60 * 1000);
            newUser.setLockUntil(lockUntil);
        }
        userService.updateById(newUser);
    }

    /**
     * 重置登录失败次数和锁定状态
     *
     * @param user  用户
     */
    private void resetLoginFail(User user) {
        if (user.getLoginFailCount() > 0 || user.getLockUntil() != null) {
            User update = new User();
            update.setId(user.getId());
            update.setLoginFailCount(0);
            update.setLockUntil(null);
            userService.updateById(update);
        }
    }
}