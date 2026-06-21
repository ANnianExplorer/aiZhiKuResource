package com.yzh.aizhikuresourcebackend.controller;

import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.domain.dto.login.EmailBindRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.login.PhoneBindRequest;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserOauthVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.UserOauthService;
import com.yzh.aizhikuresourcebackend.service.VerifyCodeService;
import com.yzh.aizhikuresourcebackend.service.WechatMpService;
import com.yzh.aizhikuresourcebackend.service.WxMpUseService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/user/bind")
public class UserBindController {

    @Resource
    private UserOauthService userOauthService;

    @Resource
    private VerifyCodeService verifyCodeService;

    @Resource
//    private WechatMpService wechatMpService;
    private WxMpUseService wechatMpService; // WxJava


    /**
     * 获取绑定微信二维码（需要登录）
     * 返回 sceneId + qrcodeUrl，前端用 sceneId 轮询绑定状态
     */
    @GetMapping("/wechat/qrcode")
    public BaseResponse<Map<String, String>> getBindWechatQrcode() {
        return ResultUtils.success(wechatMpService.createBindQrCode(UserContext.getUserId()));
    }

    /**
     * 轮询绑定微信状态
     * 返回 status: waiting / done / expired
     * done 时可能 success=true（绑定成功）或 success=false（微信已被其他账号绑定）
     */
    @GetMapping("/wechat/status")
    public BaseResponse<Map<String, Object>> checkBindWechatStatus(@RequestParam String sceneId) {
        return ResultUtils.success(wechatMpService.checkBindStatus(sceneId));
    }

    /**
     * 绑定手机号
     */
    @PostMapping("/phone")
    public BaseResponse<Boolean> bindPhone(@RequestBody PhoneBindRequest request) {
        // 1. 获取参数
        String phone = request.getPhone();
        String verifyCode = request.getVerifyCode();
        ThrowUtils.throwIf(phone == null || phone.isEmpty(), ErrorCode.PARAMS_ERROR, "手机号不能为空");
        ThrowUtils.throwIf(verifyCode == null || verifyCode.isEmpty(), ErrorCode.PARAMS_ERROR, "验证码不能为空");

        // 2. 校验验证码
        verifyCodeService.verify(request.bindType(), phone, verifyCode);

        // 3. 绑定手机号
        userOauthService.bindCredential(UserContext.getUserId(), request.bindType(), phone);

        return ResultUtils.success(true);
    }

    /**
     * 绑定邮箱
     */
    @PostMapping("/email")
    public BaseResponse<Boolean> bindEmail(@RequestBody EmailBindRequest request) {
        // 1. 获取参数
        String email = request.getEmail();
        String verifyCode = request.getVerifyCode();
        ThrowUtils.throwIf(email == null || email.isEmpty(), ErrorCode.PARAMS_ERROR, "邮箱不能为空");
        ThrowUtils.throwIf(verifyCode == null || verifyCode.isEmpty(), ErrorCode.PARAMS_ERROR, "验证码不能为空");

        // 2. 校验验证码
        verifyCodeService.verify(request.bindType(), email, verifyCode);

        // 3. 绑定邮箱
        userOauthService.bindCredential(UserContext.getUserId(), request.bindType(), email);

        return ResultUtils.success(true);
    }

    /**
     * 查询当前用户已绑定的所有凭证
     */
    @GetMapping("/list")
    public BaseResponse<List<UserOauthVO>> listCredentials() {
        return ResultUtils.success(userOauthService.listByUserId(UserContext.getUserId()));
    }

    /**
     * 解绑凭证
     */
    @PostMapping("/unbind")
    public BaseResponse<Boolean> unbind(@RequestParam String type) {
        userOauthService.unbindCredential(UserContext.getUserId(), type);
        return ResultUtils.success(true);
    }

    /**
     * 检查凭证是否已被其他用户使用
     *
     * @param  type       凭证类型（如：phone、email等）
     * @param  identifier 凭证值（如：手机号、邮箱等）
     * @return true=已被其他用户占用，false=可使用
     */
    @GetMapping("/check")
    public BaseResponse<Boolean> checkCredentialExists(@RequestParam String type, @RequestParam String identifier) {
        // 参数校验
        ThrowUtils.throwIf(type == null || type.isEmpty(), ErrorCode.PARAMS_ERROR, "凭证类型不能为空");
        ThrowUtils.throwIf(identifier == null || identifier.isEmpty(), ErrorCode.PARAMS_ERROR, "凭证值不能为空");

        // 查询凭证是否存在且属于其他用户
        var credential = userOauthService.findByTypeAndIdentifier(type, identifier);
        boolean exists = credential != null && !credential.getUserId().equals(UserContext.getUserId());

        return ResultUtils.success(exists);
    }
}