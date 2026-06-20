package com.yzh.aizhikuresourcebackend.manager.login;

import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.login.LoginRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.login.PhoneLoginRequest;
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

    @Resource
    private UserOauthService userOauthService;  // ✅ 新增

    // 锁池，内存有界（注册量有限，不会无限增长）
    private static final ConcurrentHashMap<String, Object> PHONE_LOCK_MAP = new ConcurrentHashMap<>();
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

        // 凭证是否存在，返回特殊码让前端决策
        boolean confirmRegister = phoneLoginRequest.isConfirmRegister(); // 默认为 false

        // 2. 查询凭证
        UserOauth credential = userOauthService.findByTypeAndIdentifier(LoginOauthType.PHONE.getValue(), phone);

        // 3. 凭证存在，校验验证码，获取用户信息
        User user = null;
        if (credential != null) {
            verifyCodeService.verify(LoginOauthType.PHONE.getValue(), phone, verifyCode);
            user = userService.getById(credential.getUserId());
            checkStatus(user);
            return user;
        }

        // 4. 凭证不存在，且 confirmRegister=false，校验验证码后返回特殊码让前端决策是否注册
        if (!confirmRegister) {
            // 凭证不存在，提示用户去绑定凭证，返回错误码让前端决策
            // 第一次请求：只查询，不校验验证码，返回 40301
            // ✅ 用 peek：证明用户持有有效验证码，但不消耗它
            verifyCodeService.peek(LoginOauthType.PHONE.getValue(), phone, verifyCode);
            throw new BusinessException(ErrorCode.CREDENTIAL_NOT_FOUND, "凭证未注册");
        }

        // 5. 凭证不存在，且 confirmRegister=true，注册新用户
        // 第二次请求：校验验证码 + 注册
        // 用户主动选择注册新账号 / ✅ 用 verify：这次才真正消耗验证码
        verifyCodeService.verify(LoginOauthType.PHONE.getValue(), phone, verifyCode);
        user = autoRegisterByPhone(phone);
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

    /**
     * 自动注册：synchronized 防并发，唯一索引兜底
     * userAccount 使用 UUID 前缀，不暴露手机号
     */
    private User autoRegisterByPhone(String phone) {
//        synchronized (("phone:" + phone).intern()) {
//            // 快速双重检查（避免不必要的事务开销）
//            UserOauth existing = userOauthService.findByTypeAndIdentifier(LoginOauthType.PHONE.getValue(), phone);
//            if (existing != null) {
//                return userService.getById(existing.getUserId());
//            }
//            // 不存在，委托给 userOauthService 的public方法，确保事务正确提交
//            return userOauthService.registerByCredential(LoginOauthType.PHONE.getValue(), phone, UserConstant.DEFAULT_REGISTER_PASSWORD);
//        }
        Object lock = PHONE_LOCK_MAP.computeIfAbsent(phone, k -> new Object());
        synchronized (lock) {
            UserOauth existing = userOauthService.findByTypeAndIdentifier(
                    LoginOauthType.PHONE.getValue(), phone);
            if (existing != null) {
                return userService.getById(existing.getUserId());
            }
            User user = userOauthService.registerByCredential(
                    LoginOauthType.PHONE.getValue(), phone, UserConstant.DEFAULT_REGISTER_PASSWORD);
            PHONE_LOCK_MAP.remove(phone); // 注册完即时清理
            return user;
        }
//            // 双重检查，拿到到锁后，再次检查
//            LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>();
//            wrapper.eq(User::getPhone, phone);
//            User existUser = userService.getOne(wrapper);
//            if (existUser != null) return existUser;
//
//            // user 不存在，需要注册
//            User newUser = new User();
//            newUser.setUserAccount("phoneU" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
//            newUser.setPhone(phone);
//            newUser.setUserName("用户" + phone.substring(phone.length() - 4));
//            newUser.setUserRole("user");
//            newUser.setUserPassword(BCrypt.hashpw(UserConstant.DEFAULT_REGISTER_PASSWORD, BCrypt.gensalt()));
//            newUser.setNeedResetPassword(1);
//            newUser.setIsDelete(0);  // ✅ 显式设置未删除状态
//            try {
//                userService.save(newUser);
//            } catch (DuplicateKeyException e) {
//                // 唯一索引冲突（极端并发），重新查询返回
//                // 这样做的返回的是 用户信息，而不是 null，避免了重复注册的风险
//                return userService.getOne(new LambdaQueryWrapper<User>().eq(User::getPhone, phone));
//            } catch (Exception e) {
//                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "手机自动注册失败");
//            }
//            return newUser;
//        }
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