package com.yzh.aizhikuresourcebackend.service;

/**
 * 邮件发送服务接口
 *
 * @author yzh
 * @since 2026/6/9
 */
public interface EmailService {
    /**
     * 发送验证码邮件
     *
     * @param to   收件人邮箱
     * @param code 6位验证码
     */
    void send(String to, String code);
}