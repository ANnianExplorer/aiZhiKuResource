package com.yzh.aizhikuresourcebackend.manager.login;

import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.login.EmailLoginRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.login.LoginRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;
import com.yzh.aizhikuresourcebackend.domain.enums.LoginOauthType;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.UserOauthService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.VerifyCodeService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

@Component
public class EmailLoginStrategy implements LoginStrategy {

    @Resource
    private UserService userService;

    @Resource
    private VerifyCodeService verifyCodeService;

    @Resource
    private UserOauthService userOauthService;  // ✅ 新增

    // 锁池，内存有界（注册量有限，不会无限增长）
    private static final ConcurrentHashMap<String, Object> EMAIL_LOCK_MAP = new ConcurrentHashMap<>();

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

        // 凭证是否存在，返回特殊码让前端决策
        boolean confirmRegister = emailLoginRequest.isConfirmRegister(); // 默认为 false

        // 2. 查询凭证
        UserOauth credential = userOauthService.findByTypeAndIdentifier(LoginOauthType.EMAIL.getValue(), email);

        // 3. 凭证存在，校验验证码，获取用户信息
        User user = null;
        if (credential != null) {
            verifyCodeService.verify(LoginOauthType.EMAIL.getValue(), email, verifyCode);
            user = userService.getById(credential.getUserId());
            checkStatus(user);
            return user;
        }

        // 4. 凭证不存在，且 confirmRegister=false，校验验证码后返回特殊码让前端决策是否注册
        if (!confirmRegister) {
            // 凭证不存在，提示用户去绑定凭证，返回错误码让前端决策
            // 第一次请求：只查询，不校验验证码，返回 40301
            // ✅ 用 peek：证明用户持有有效验证码，但不消耗它
            verifyCodeService.peek(LoginOauthType.EMAIL.getValue(), email, verifyCode);
            throw new BusinessException(ErrorCode.CREDENTIAL_NOT_FOUND);
        }

        // 5. 凭证不存在，且 confirmRegister=true，注册新用户
        // 第二次请求：校验验证码 + 注册
        // 用户主动选择注册新账号 / ✅ 用 verify：这次才真正消耗验证码
        verifyCodeService.verify(LoginOauthType.EMAIL.getValue(), email, verifyCode);
        user = autoRegisterByEmail(email);
        // 4. 用户登录前还有查看是否 封禁 或 删除
        checkStatus(user);
        return user;
    }

    /**
     * 检测用户状态
     *
     * @param user 用户
     */
    private static void checkStatus(User user) {
        if (UserEnums.BAN.getValue().equals(user.getUserRole()) || Integer.valueOf(1).equals(user.getIsDelete())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号已被封禁，请联系管理员");
        }
    }

    @Override
    public String supportType() { return "email"; }

    /**
     * 自动注册入口
     *
     * 设计要点：
     * ① synchronized 在外层方法（非 Spring 管理的代理方法），覆盖完整的注册过程
     * ② 实际的"创建用户 + 写凭证"委托给 userOauthService.registerByCredential()：
     *    - 该方法是 public，Spring @Transactional 能正确代理
     *    - 使用 REQUIRES_NEW 传播级别，确保自己提交自己的事务
     *    - registerByCredential 返回时事务已提交，锁释放前 DB 数据已可见
     * ③ synchronized 释放锁 → 下一个线程进入 → 双重检查看到已提交数据 ✅
     *
     * ❌ 原始写法的错误：@Transactional 加在 private 方法上，Spring AOP 无法拦截，
     *    注解形同虚设，两步写操作没有事务保护，任一步失败产生数据不一致。
     */

    /**
     * 邮箱自动注册
     *
     * @param email 邮箱
     * @return 注册用户
     */

    private User autoRegisterByEmail(String email) {
//        synchronized (("email:" + email).intern()) {
//            // 快速双重检查（避免不必要的事务开销）
//            UserOauth existing = userOauthService.findByTypeAndIdentifier(LoginOauthType.EMAIL.getValue(), email);
//            if (existing != null) {
//                return userService.getById(existing.getUserId());
//            }
//            // 不存在，委托给 userOauthService 的public方法，确保事务正确提交
//            return userOauthService.registerByCredential(LoginOauthType.EMAIL.getValue(), email, UserConstant.DEFAULT_REGISTER_PASSWORD);
//        }
        Object lock = EMAIL_LOCK_MAP.computeIfAbsent(email, k -> new Object());
        synchronized (lock) {
            UserOauth existing = userOauthService.findByTypeAndIdentifier(
                    LoginOauthType.EMAIL.getValue(), email);
            if (existing != null) {
                return userService.getById(existing.getUserId());
            }
            User user = userOauthService.registerByCredential(
                    LoginOauthType.EMAIL.getValue(), email, UserConstant.DEFAULT_REGISTER_PASSWORD);
            EMAIL_LOCK_MAP.remove(email); // 注册完即时清理
            return user;
        }

//            LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
//            wrapper.eq(User::getEmail, email);
//            User existing = userService.getOne(wrapper);
//            if (existing != null) return existing;
//
//            String prefix = email.substring(0, email.indexOf("@"));
//            User newUser = new User();
//            newUser.setUserAccount("emailU_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
//            newUser.setEmail(email);
//            newUser.setUserName(prefix.length() > 10 ? prefix.substring(0, 10) : prefix);
//            newUser.setUserRole("user");
//            newUser.setUserPassword(BCrypt.hashpw(UserConstant.DEFAULT_REGISTER_PASSWORD, BCrypt.gensalt()));
//            newUser.setNeedResetPassword(1);
//            newUser.setIsDelete(0);  // 显式设置未删除状态
//            try {
//                userService.save(newUser);
//            } catch (DuplicateKeyException e) {
//                return userService.getOne(new LambdaQueryWrapper<User>().eq(User::getEmail, email));
//            } catch (Exception e) {
//            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "邮箱自动注册失败");
//        }
//            return newUser;
//        }
    }
}