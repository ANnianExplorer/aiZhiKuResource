package com.yzh.aizhikuresourcebackend.service;

/**
 * 短信发送服务接口
 * 实现类：AliyunSmsServiceImpl（阿里云 Dysms）
 *
 * @author yzh
 * @since 2026/6/9
 */
public interface SmsService {
    /**
     * 发送短信验证码
     *
     * @param phone 手机号（已在 VerifyCodeService 层完成格式校验）
     * @param code  6位验证码
     */
    void send(String phone, String code);
}