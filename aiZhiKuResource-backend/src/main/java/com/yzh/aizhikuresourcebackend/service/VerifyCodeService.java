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

    /**
     * 只校验验证码正确性，不消耗（不从 Redis 删除）
     * 适用于"首次探测凭证"场景：
     *   先证明用户持有有效验证码，再返回 40301
     *   验证码留到第二次真正登录/注册时再消耗
     */
    void peek(String type, String target, String code);
}
