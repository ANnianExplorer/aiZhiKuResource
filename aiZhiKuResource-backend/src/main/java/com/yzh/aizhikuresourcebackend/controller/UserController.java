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
import com.yzh.aizhikuresourcebackend.utils.RateLimitUtils;
import com.yzh.aizhikuresourcebackend.utils.TrustedClientIpResolver;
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

    @Resource
    private TrustedClientIpResolver trustedClientIpResolver;

    @Resource
    private RateLimitUtils rateLimitUtils;

    /**
     * Cookie Secure 配置：开发环境为 false，生产环境为 true
     * 通过 application.yml 中的 cookie.secure 配置
     */
    @Value("${cookie.secure:false}")
    private boolean cookieSecure;


    // ======================== 验证码 ========================

    /**
     * 获取图形验证码（密码登录/注册前调用）
     * 按可信客户端 IP 限流（30 次/分钟）防高频刷图耗尽 CPU 与 Redis 内存；若传入 oldKey 则顺带销毁旧验证码。
     */
    @GetMapping("/captcha")
    public BaseResponse<CaptchaVO> getCaptcha(@RequestParam(required = false) String oldKey,
                                              HttpServletRequest request) {
        String ip = trustedClientIpResolver.resolve(request);
        ThrowUtils.throwIf(!rateLimitUtils.checkAllowed("rate:captcha:ip:" + ip, 30, 60),
                ErrorCode.OPERATION_ERROR, "获取验证码过于频繁，请稍后再试");
        if (StringUtils.hasText(oldKey)) {
            captchaService.discardCaptcha(oldKey);
        }
        return ResultUtils.success(captchaService.generateCaptcha());
    }

    /**
     * 发送短信/邮箱验证码
     * @param type    验证码类型，"phone" 或 "email"
     * @param target  手机号或邮箱地址
     * @param request 用于通过可信代理解析客户端真实 IP 进行限流（防伪造 X-Forwarded-For 绕过）
     */
    @PostMapping("/send-verify-code")
    public BaseResponse<Boolean> sendVerifyCode(@RequestParam String type,
                                                @RequestParam String target,
                                                HttpServletRequest request) {
        String ip = trustedClientIpResolver.resolve(request);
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
      * 未显式传 deviceId 时，自动从 JwtInterceptor 注入的 loginDeviceId 读取本设备 UUID，
      * 精准吊销该设备的 RefreshToken，并由服务端清除 HttpOnly refresh_token Cookie（不影响其他在线设备）。
      */
     @PostMapping("/logout")
     public BaseResponse<Boolean> userLogout(
             @RequestParam(required = false) String deviceId, HttpServletRequest request, HttpServletResponse response) {
         if (deviceId == null) deviceId = java.util.Objects.toString(request.getAttribute("loginDeviceId"), "default");
         Long userId = UserContext.getUserId();
         loginService.logout(userId, deviceId);
         CookieUtils.clearRefreshTokenCookie(response);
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
     public BaseResponse<UserVO> updateByUser(@RequestBody UserUpdateWrapperRequest wRequest, HttpServletRequest request) {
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

         // 3. 构造增量更新（避免全实体 updateById 覆写 tokenVersion）
         User changes = new User();
         BeanUtils.copyProperties(updateRequest, changes);
         var update = userService.lambdaUpdate().eq(User::getId, userId);
         if (editRequest != null) {
             String password = editRequest.getNewPassword();
             ThrowUtils.throwIf(password == null || password.length() < 6
                             || !password.equals(editRequest.getCheckPassword()),
                     ErrorCode.PARAMS_ERROR, "新密码至少六位且两次输入须一致");
             if (Integer.valueOf(1).equals(user.getNeedResetPassword())) {
                 // 未设密账号首次设密：必须持有本次凭证登录刚签发的首张 AT（freshCredentialLogin=true），防静默刷新会话越权设密
                 ThrowUtils.throwIf(!Boolean.TRUE.equals(request.getAttribute("freshCredentialLogin")),
                         ErrorCode.NO_AUTH_ERROR, "请先通过已绑定的方式重新登录，再设置密码");
             } else {
                 // 已设密账号改密：校验旧密码（兼容历史 MD5 与 BCrypt）
                 ThrowUtils.throwIf(!StringUtils.hasText(editRequest.getOldPassword())
                                 || !verifyPassword(editRequest.getOldPassword(), user.getUserPassword()),
                         ErrorCode.PARAMS_ERROR, "旧密码错误");
             }
             // CAS 比对旧密文防止并发双改密，同时在 SQL 层原子递增 tokenVersion 使全端旧 AT 立即失效
             update.eq(User::getUserPassword, user.getUserPassword())
                     .setSql("tokenVersion = COALESCE(tokenVersion, 0) + 1");
             changes.setUserPassword(BCrypt.hashpw(password, BCrypt.gensalt()));
             changes.setNeedResetPassword(0);
         }
         changes.setId(null);
         ThrowUtils.throwIf(!update.update(changes), ErrorCode.OPERATION_ERROR, "更新失败，请刷新后重试");
         if (editRequest != null) {
             // 密码已变更且 tokenVersion 已递增，回收全端 Redis RT 与 Sa-Token SPACE 会话
             loginService.clearSessions(userId);
         }
         user = userService.getById(userId);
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
