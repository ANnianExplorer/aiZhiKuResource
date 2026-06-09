package com.yzh.aizhikuresourcebackend.manager.login;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.login.EmailLoginRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.login.LoginRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.VerifyCodeService;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class EmailLoginStrategy implements LoginStrategy {

    @Resource
    private UserService userService;

    @Resource
    private VerifyCodeService verifyCodeService;
    

    /**
     * 邮箱登录
     *
     * @param request 登录请求
     * @return 登录用户
     */
    @Override
    public User execute(LoginRequest request) {
        // 1. 获取参数
        EmailLoginRequest emailLoginRequest = (EmailLoginRequest) request;
        String email = emailLoginRequest.getEmail();
        String verifyCode = emailLoginRequest.getVerifyCode();

        // 2. 校验验证码
        verifyCodeService.verify("email", email, verifyCode); // 验证码这一块就保证了安全性前提，因为非被人邮箱是无法获取验证码的，所以后续的注册登录流程也就无法被恶意触发了

        // 3. 数据库层面的校验
        LambdaQueryWrapper<User> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(User::getEmail, email);
        User user = userService.getOne(queryWrapper);

        // 如果 用户不存在 ，直接注册登录
        // 但是要 （synchronized + 唯一索引双重防并发），防止同一个邮箱在同一时间注册
        if (user == null) {
            user = autoRegisterByEmail(email);
        }

        // 4. 用户登录前还有查看是否 封禁 或 删除
        if (UserEnums.BAN.getValue().equals(user.getUserRole()) || Integer.valueOf(1).equals(user.getIsDelete())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号已被封禁，请联系管理员");
        }

        return user;
    }

    @Override
    public String supportType() { return "email"; }

    /**
     * 邮箱自动注册
     *
     * @param email 邮箱
     * @return 注册用户
     */
    private User autoRegisterByEmail(String email) {
        synchronized (("email:" + email).intern()) {
            LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(User::getEmail, email);
            User existing = userService.getOne(wrapper);
            if (existing != null) return existing;

            String prefix = email.substring(0, email.indexOf("@"));
            User newUser = new User();
            newUser.setUserAccount("emailU_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
            newUser.setEmail(email);
            newUser.setUserName(prefix.length() > 10 ? prefix.substring(0, 10) : prefix);
            newUser.setUserRole("user");
            newUser.setUserPassword(BCrypt.hashpw(UserConstant.DEFAULT_REGISTER_PASSWORD, BCrypt.gensalt()));
            newUser.setNeedResetPassword(1);
            newUser.setIsDelete(0);  // 显式设置未删除状态
            try {
                userService.save(newUser);
            } catch (DuplicateKeyException e) {
                return userService.getOne(new LambdaQueryWrapper<User>().eq(User::getEmail, email));
            } catch (Exception e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "邮箱自动注册失败");
        }
            return newUser;
        }
    }
}