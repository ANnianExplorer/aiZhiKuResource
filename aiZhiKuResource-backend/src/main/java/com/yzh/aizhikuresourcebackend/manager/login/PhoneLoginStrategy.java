package com.yzh.aizhikuresourcebackend.manager.login;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.login.LoginRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.login.PhoneLoginRequest;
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

/**
 * 手机号登录策略
 *
 * @author yzh
 * @since 2026/6/8
 **/
@Component
public class PhoneLoginStrategy implements LoginStrategy {

    @Resource
    private UserService userService;

    @Resource
    private VerifyCodeService verifyCodeService;

    /**
     * 手机号登录
     *
     * @param request 登录请求
     * @return 用户信息
     */
    @Override
    public User execute(LoginRequest request) {
        // 1. 获取参数
        PhoneLoginRequest phoneLoginRequest = (PhoneLoginRequest) request;
        String phone = phoneLoginRequest.getPhone();
        String verifyCode = phoneLoginRequest.getVerifyCode();

        // 2. 校验验证码
        verifyCodeService.verify("phone", phone, verifyCode); // 验证码这一块就保证了安全性前提，因为非被人手机号是无法获取验证码的，所以后续的注册登录流程也就无法被恶意触发了

        // 3. 数据库层面的校验
        LambdaQueryWrapper<User> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(User::getPhone, phone);
        User user = userService.getOne(queryWrapper);

        // 如果 用户不存在 ，直接注册登录
        // 但是要 （synchronized + 唯一索引双重防并发），防止同一个手机号在同一时间注册
        if (user == null) {
            user = autoRegisterByPhone(phone);
        }

        // 4. 用户登录前还有查看是否 封禁 或 删除
        if (UserEnums.BAN.getValue().equals(user.getUserRole()) || Integer.valueOf(1).equals(user.getIsDelete())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号已被封禁，请联系管理员");
        }

        // 5. 返回用户信息
        return user;
    }

    /**
     * 自动注册：synchronized 防并发，唯一索引兜底
     * userAccount 使用 UUID 前缀，不暴露手机号
     */
    private User autoRegisterByPhone(String phone) {
        synchronized (("phone:" + phone).intern()) {
            // 双重检查，拿到到锁后，再次检查
            LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>();
            wrapper.eq(User::getPhone, phone);
            User existUser = userService.getOne(wrapper);
            if (existUser != null) return existUser;

            // user 不存在，需要注册
            User newUser = new User();
            newUser.setUserAccount("phoneU" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
            newUser.setPhone(phone);
            newUser.setUserName("用户" + phone.substring(phone.length() - 4));
            newUser.setUserRole("user");
            newUser.setUserPassword(BCrypt.hashpw(UserConstant.DEFAULT_REGISTER_PASSWORD, BCrypt.gensalt()));
            newUser.setNeedResetPassword(1);
            newUser.setIsDelete(0);  // ✅ 显式设置未删除状态
            try {
                userService.save(newUser);
            } catch (DuplicateKeyException e) {
                // 唯一索引冲突（极端并发），重新查询返回
                // 这样做的返回的是 用户信息，而不是 null，避免了重复注册的风险
                return userService.getOne(new LambdaQueryWrapper<User>().eq(User::getPhone, phone));
            } catch (Exception e) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "手机自动注册失败");
            }
            return newUser;
        }
    }
    /**
     *  ---
     *   四、DuplicateKeyException 处理逻辑
     *
     *   场景： 极端并发下，两个请求同时注册同一个手机号
     *
     *   T1: 用户A 请求注册 138xxx
     *   T2: 用户B 请求注册 138xxx
     *   T3: 用户A 检查手机号不存在 ✓
     *   T4: 用户B 检查手机号不存在 ✓
     *   T5: 用户A 插入成功 ✓
     *   T6: 用户B 插入失败（DuplicateKeyException）
     *
     *   代码处理：
     *   try {
     *       userService.save(newUser);
     *   } catch (DuplicateKeyException e) {
     *       // 查询并返回已存在的用户
     *       return userService.getOne(...);
     *   }
     *
     *   为什么返回查询结果而不是抛异常？
     *   - 用户已存在，返回用户信息
     *   - 避免返回 null 或错误
     *   - 保证用户体验
     *
     *   ---
     *   五、安全性分析
     *
     *   问题： 用户B 不是手机号主人，却得到了用户A 的信息？
     *
     *   答案： 代码是安全的，因为有验证码验证作为前置条件
     *
     *   // 1. 先验证验证码
     *   verifyCodeService.verify("phone", phone,
     *   verifyCode);
     *
     *   // 2. 再处理注册逻辑
     *   if (user == null) {
     *       user = autoRegisterByPhone(phone);
     *   }
     *
     *   用户B 要想触发 DuplicateKeyException，必须：
     *   1. ✅  有正确的验证码（从用户A 手机获取）
     *   2. ✅  与用户A 并发请求
     *
     *   结论：
     *   - 恶意攻击者无法获取验证码 → 无法触发漏洞
     *   - 验证码机制保证了安全性
     */

    /**
     * 支持的登录方式
     *
     * @return 登录方式
     */
    @Override
    public String supportType() {
        return "phone";
    }
}