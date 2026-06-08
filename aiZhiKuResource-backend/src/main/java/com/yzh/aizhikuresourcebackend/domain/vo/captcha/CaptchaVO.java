package com.yzh.aizhikuresourcebackend.domain.vo.captcha;

import lombok.Data;

import java.io.Serializable;

/**
 * 图形验证码返回给前端的封装类
 *
 * @author yzh
 * @since 2026/6/8
 **/
@Data
public class CaptchaVO implements Serializable {
    /**
     * 验证码的 key
     */
    private String captchaKey;

    /**
     * 验证码的图片
     */
    private String base64Image;


    private static final long serialVersionUID = 1L;
}