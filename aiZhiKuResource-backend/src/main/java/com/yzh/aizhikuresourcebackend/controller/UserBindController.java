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
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/user/bind")
public class UserBindController {

    @Resource
    private UserOauthService userOauthService;

    @Resource
    private VerifyCodeService verifyCodeService;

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
}