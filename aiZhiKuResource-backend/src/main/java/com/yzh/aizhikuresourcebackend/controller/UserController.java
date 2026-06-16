package com.yzh.aizhikuresourcebackend.controller;

import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.domain.dto.login.EmailLoginRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.login.PasswordLoginRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.login.PhoneLoginRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.user.UserRegisterRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.user.userUpdate.UserOnlyUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.user.userUpdate.UserPasswordEditRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.user.userUpdate.UserUpdateWrapperRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.captcha.CaptchaVO;
import com.yzh.aizhikuresourcebackend.domain.vo.login.LoginResult;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserLoginVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.CaptchaService;
import com.yzh.aizhikuresourcebackend.service.LoginService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.VerifyCodeService;
import com.yzh.aizhikuresourcebackend.utils.CookieUtils;
import com.yzh.aizhikuresourcebackend.utils.IpUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * @author yzh
 * @since 2026/4/11
 *
 * // modify 2026/6/8 by yzh: 1) 增加验证码相关接口；2) 登录接口改造为 LoginService.login()，统一处理登录逻辑；3) 获取当前用户改为 UserContext.getUserId()，解耦认证实现；4) 更新用户信息改造，增加密码修改和安全校验。
 * // modify 2026/6/9 by yzh:2 ) 1) 增加手机/邮件登录接口；2）ip 处理改为 IpUtils.getClientIp()，统一处理；3）发送邮箱和邮件登录接口
 **/
@RestController
@RequestMapping("/user")
public class UserController {

    @Resource
    // @Autowired 也可以，但是 @Resource 更加推荐，因为 @Autowired 会有注入顺序的问题，@Resource 默认按照名称注入，如果名称相同，则按照类型注入。
    // @Resource 默认安装名称进行注入，而 @Autowired 默认按照类型进行注入，如果有多个同类型的 Bean，则需要配合 @Qualifier 注解指定 Bean 的名称。
    private UserService userService;

    @Resource
    private LoginService loginService;

    @Resource
    private CaptchaService captchaService;

    @Resource
    private VerifyCodeService verifyCodeService;

    /**
     * Cookie Secure 配置：开发环境为 false，生产环境为 true
     * 通过 application.yml 中的 cookie.secure 配置
     */
    @Value("${cookie.secure:false}")
    private boolean cookieSecure;


    // ======================== 验证码 ========================

    /**
     * 获取图形验证码（密码登录/注册前调用）
     */
    @GetMapping("/captcha")
    public BaseResponse<CaptchaVO> getCaptcha() {
        return ResultUtils.success(captchaService.generateCaptcha());
    }

    /**
     * 发送短信/邮箱验证码
     * @param type  验证码类型，"phone" 或 "email"
     * @param target 手机号或邮箱地址
     * @param request 用于获取客户端 IP 进行限流
     */
    @PostMapping("/send-verify-code")
    public BaseResponse<Boolean> sendVerifyCode(@RequestParam String type,
                                                @RequestParam String target,
                                                HttpServletRequest request) {
        // 获取客户端 IP
        String ip = IpUtils.getClientIp(request);
        verifyCodeService.send(type, target, ip);
        return ResultUtils.success(true);
    }
    /**
     * 用户注册接口
     *
     * 改造点：1) 增加图形验证码校验
     *        2) UserService.userRegister 内部改用 BCrypt 加密
     */
    @PostMapping("/register")
    // @RequestBody 表示接收的是 JSON 数据，如果不加 @RequestBody，则表示接收的是表单数据
    public BaseResponse<Long> userRegister(@RequestBody UserRegisterRequest userRegisterRequest) {
        ThrowUtils.throwIf(userRegisterRequest == null, ErrorCode.PARAMS_ERROR);

        // 图形验证码校验（一次性，防机器人批量注册）
        captchaService.verifyCaptcha(userRegisterRequest.getCaptchaKey(), userRegisterRequest.getCaptchaCode());

        Long userRegister = userService.userRegister(userRegisterRequest);
        return ResultUtils.success(userRegister);
    }

     /**
     * 用户登录接口
     */
    /**
     * 账号密码登录（兼容旧接口路径 /user/login）
     * ⚠️ 修复：返回类型改为 LoginResult，与手机/邮件登录统一，前端能拿到 accessToken
     */
    @PostMapping("/login")
    public BaseResponse<LoginResult> userLogin(@RequestBody @Validated PasswordLoginRequest req,
                                               HttpServletResponse response) {
        LoginResult result = loginService.login(req.getLoginType(), req);
        CookieUtils.setRefreshTokenCookie(response, result.getRefreshToken(), 7, cookieSecure);
        result.setRefreshToken(null); // RefreshToken 已写入 Cookie，响应体不暴露
        return ResultUtils.success(result);
    }
     // ==== 改为 上面 使用 jwt 登录方案 ====
//     @PostMapping("/login")
//     // @RequestParam 表示接收的是表单数据，如果不加 @RequestParam，则表示接收的是 JSON 数据
//     public BaseResponse<UserLoginVO> userLogin(@RequestBody UserLoginRequest userLoginRequest, HttpServletRequest request) {
//         ThrowUtils.throwIf(userLoginRequest == null, ErrorCode.PARAMS_ERROR);
//         String userAccount = userLoginRequest.getUserAccount();
//         String userPassword = userLoginRequest.getUserPassword();
//         UserLoginVO user = userService.userLogin(userAccount, userPassword, request);
//         return ResultUtils.success(user);
//     }

    /**
     * 手机验证码登录
     */
    @PostMapping("/login/phone")
    public BaseResponse<LoginResult> phoneLogin(@RequestBody @Validated PhoneLoginRequest req,
                                               HttpServletResponse response) {
        LoginResult result = loginService.login(req.getLoginType(), req);
        CookieUtils.setRefreshTokenCookie(response, result.getRefreshToken(), 7, cookieSecure);
        result.setRefreshToken(null); // 不在响应体中返回 RefreshToken
        return ResultUtils.success(result);
    }
    /**
     * 邮箱验证码登录
     */
    @PostMapping("/login/email")
    public BaseResponse<LoginResult> emailLogin(@RequestBody @Validated EmailLoginRequest req,
                                                HttpServletResponse response) {
        LoginResult result = loginService.login(req.getLoginType(), req);
        CookieUtils.setRefreshTokenCookie(response, result.getRefreshToken(), 7, cookieSecure);
        result.setRefreshToken(null);
        return ResultUtils.success(result);
    }

     /**
     * 获取当前登录用户
      *  统一使用 UserContext 获取当前用户
     */
     @GetMapping("/get/currentUser")
     public BaseResponse<UserLoginVO> getCurrentUser() {
         Long userId = UserContext.getUserId();// 可以直接获取用户 ID
         User currentUser = userService.getById(userId);
         if (currentUser == null || currentUser.getIsDelete() == 1) {
             throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "用户不存在");
         }
         return ResultUtils.success(userService.getUserLoginVO(currentUser));
     }

//    @GetMapping("/get/currentUser")
//    public BaseResponse<UserLoginVO> getCurrentUser(HttpServletRequest request) {
//        User currentUser = userService.getCurrentUser(request);
//        UserLoginVO user = userService.getUserLoginVO(currentUser);
//        return ResultUtils.success(user);
//    }

     /**
      * 用户注销接口（退出当前设备）
      *
      * 吊销当前设备的 RefreshToken；AccessToken 无状态，15 分钟后自然过期。
      * 如需立即失效所有设备，调用 /logout/all 接口。
      * deviceId 从请求参数中获取，默认 "default"。
      */
     @PostMapping("/logout")
     public BaseResponse<Boolean> userLogout(
             @RequestParam(defaultValue = "default") String deviceId) {
         Long userId = UserContext.getUserId();
         loginService.logout(userId, deviceId);
         return ResultUtils.success(true);
     }

//    @PostMapping("/logout")
//    public BaseResponse<Boolean> userLogout(HttpServletRequest request) {
//        return ResultUtils.success(userService.userLogout(request));
//    }
    // ======================== Token 管理 ========================

    /**
     * 刷新 Token（前端 AccessToken 过期时自动调用）
     * RefreshToken 由 HttpOnly Cookie 自动携带，后端从 Cookie 读取
     */
    @PostMapping("/refresh-token")
    public BaseResponse<LoginResult> refreshToken(HttpServletRequest request,
                                                  HttpServletResponse response) {
        String refreshToken = CookieUtils.getRefreshToken(request);
        if (!StringUtils.hasText(refreshToken)) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        LoginResult result = loginService.refreshToken(refreshToken);
        // 新 RefreshToken 写入 Cookie，旧 Cookie 自动覆盖
        CookieUtils.setRefreshTokenCookie(response, result.getRefreshToken(), 7, cookieSecure);
        result.setRefreshToken(null);
        return ResultUtils.success(result);
    }

     /**
      * 更新用户信息接口
      *
      * 改造点：从旧的 userService.getCurrentUser(request)（依赖 Sa-Token Session）
      *         改为 UserContext.getUserId()（依赖 JWT，由 JwtInterceptor 注入 ThreadLocal）。
      * 好处：Sa-Token Session 可能比 JWT 先过期，旧实现会抛 NotLoginException；
      *       新实现只要 JWT 有效即可正常访问，与整体认证架构保持一致。
      */
     @PostMapping("/update")
     public BaseResponse<UserVO> updateByUser(@RequestBody UserUpdateWrapperRequest wRequest) {
         UserPasswordEditRequest editRequest = wRequest.getEditRequest();
         UserOnlyUpdateRequest updateRequest = wRequest.getUpdateRequest();
         ThrowUtils.throwIf(updateRequest == null, ErrorCode.PARAMS_ERROR);

         // 1. 从 JWT ThreadLocal 获取当前用户 ID（JwtInterceptor 已验证 Token 有效性）
         Long userId = UserContext.getUserId();
         User user = userService.getById(userId);
         ThrowUtils.throwIf(user == null || user.getIsDelete() == 1, ErrorCode.NOT_FOUND_ERROR, "用户不存在");

         // 2. 只能编辑自己的信息
         ThrowUtils.throwIf(!userId.equals(updateRequest.getId()), ErrorCode.OPERATION_ERROR, "只能编辑自己的信息");

         // 判断账号是否存在，如果存在且不是当前用户，则不允许修改
         if (StringUtils.hasText(updateRequest.getUserAccount())) {
             boolean accountExist = userService.checkAccountExist(userId, updateRequest.getUserAccount());
             ThrowUtils.throwIf(accountExist, ErrorCode.OPERATION_ERROR, "账号已存在，请更换修改内容");
         }

         BeanUtils.copyProperties(updateRequest, user);
         // 3. 修改密码
         boolean passwordChanged = false;
         if (editRequest != null) {
             ThrowUtils.throwIf(editRequest.getOldPassword() == null || editRequest.getNewPassword() == null,
                     ErrorCode.PARAMS_ERROR, "密码不能为空");
//             ThrowUtils.throwIf(!user.getUserPassword().equals(userService.getEncryptPassword(editRequest.getOldPassword())),
//                     ErrorCode.PARAMS_ERROR, "旧密码错误");
             // 静默升级密码，如果是 旧 MD5 格式，升级为 BCrypt格式
             ThrowUtils.throwIf(!verifyPassword(BCrypt.hashpw(editRequest.getOldPassword(), BCrypt.gensalt()), user.getUserPassword()) == false,
                     ErrorCode.PARAMS_ERROR, "旧密码错误");
             ThrowUtils.throwIf(!editRequest.getNewPassword().equals(editRequest.getCheckPassword()),
                     ErrorCode.PARAMS_ERROR, "新密码与确认密码不相同");
//             user.setUserPassword(userService.getEncryptPassword(editRequest.getNewPassword()));

             user.setUserPassword(BCrypt.hashpw(editRequest.getNewPassword(), BCrypt.gensalt())); // 使用 BCrypt 加密新密码

             passwordChanged = true;
         }

         // ⚠️ 修改密码后必须立即使所有 Token 失效：tokenVersion++ + 吊销所有 RT + 清 Sa-Token 会话
         // 否则攻击者持有的旧 AccessToken 在 15 分钟内仍可使用
         if (passwordChanged) {

             // 用于 手机号或邮箱登录 的强制重置密码标记，用户主动修改密码后取消强制重置标记
             user.setNeedResetPassword(0); // 用户主动改过密码，取消强制重置标记

             loginService.revokeAllAfterPasswordChange(user.getId());
         }

         boolean update = userService.updateById(user);
         ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新失败");


         return ResultUtils.success(userService.getUserVO(user));
     }


     /**
      * 验证密码
      *
      * @param rawPassword  明文密码
      * @param storedPassword  密文密码
      * @return  true：验证成功，false：验证失败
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
}
