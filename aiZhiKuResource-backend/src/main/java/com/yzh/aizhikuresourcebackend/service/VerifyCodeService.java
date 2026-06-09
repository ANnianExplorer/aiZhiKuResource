package com.yzh.aizhikuresourcebackend.service;

/**
 * 邮箱+手机号验证码接口
 *
 * @author yzh
 * @since 2026/6/9
 **/
public interface VerifyCodeService {
    /**
     * 发送验证码
     *
     * @param type   phone / email
     * @param target 手机号 / 邮箱
     * @param ip     客户端 IP（用于 IP 限流）
     */
    void send(String type, String target, String ip);

    /**
     * 验证码校验
     *
     * @param type   phone / email
     * @param target 手机号 / 邮箱
     * @param code   验证码
     */
    void verify(String type, String target, String code);
}
