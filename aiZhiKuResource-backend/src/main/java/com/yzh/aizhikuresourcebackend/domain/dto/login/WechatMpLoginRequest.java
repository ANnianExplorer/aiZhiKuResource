package com.yzh.aizhikuresourcebackend.domain.dto.login;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 微信公众号登录请求
 *
 * @author yzh
 * @since 2026/6/8
 **/
@Data
@EqualsAndHashCode(callSuper = true)
public class WechatMpLoginRequest extends LoginRequest implements Serializable {

    /**
     * 登录场景 ID
     */
    private String sceneId;      // 扫码场景 ID（轮询成功后前端传回）

    private static final long serialVersionUID = 1L;

    @Override
    public String getLoginType() { return "wechat_mp"; }
}