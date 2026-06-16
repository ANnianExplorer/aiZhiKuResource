package com.yzh.aizhikuresourcebackend.utils;

import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;

/**
 * 限流工具类
 *
 * @author yzh
 * @since 2026/6/1
 **/
@Component
public class RateLimitUtils {

    /**
     * Lua 原子限流脚本
     * 返回 true = 放行，false = 拒绝
     */
    // 使用了 jdk15+ 的文本块（Text Blocks）特性，保持 Lua 脚本的原始格式，增强可读性
            // 有一个固有的理论缺陷——“固定窗口临界突发”（也就是大白话说的：卡点钻空子）
            // 你规定的本意是【任意一段连续的60秒内，最多发生5次】。 但在黑客眼中，他在短短的 2 秒钟（第59秒~第61秒）之间，成功让你通过了 10次 请求！如果放大到“一分钟限1000次”，这种临界点的突发流量，很容易把你后端的服务器或数据库瞬间压垮
            // 小知识：如果有更平滑严苛的需求，业界的进阶玩法是采用滑动窗口（ZSET）、令牌桶（Token Bucket） 或者 漏桶算法。但在你们这个验证码、普通防刷的场景下，为了这百万分之一的秒级卡点而去引重型锁是不划算的，所以目前这个机制恰到好处。
    private static final String RATE_LIMIT_SCRIPT =
            """
            local key = KEYS[1]
            local limit = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local current = redis.call('INCR', key)
            if current == 1 then redis.call('EXPIRE', key, window) end
            return current <= limit and 1 or 0
            """;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 判断是否允许访问
     * @param key    限流 Key（如 rate:ip:127.0.0.1:sms）
     * @param limit  时间窗口内最大次数
     * @param window 时间窗口（秒）
     * @return true = 允许，false = 超限
     */
    public boolean checkAllowed(String key, int limit, int window) {
        Long result = stringRedisTemplate.execute(
                new DefaultRedisScript<>(RATE_LIMIT_SCRIPT, Long.class),
                Collections.singletonList(key),
                String.valueOf(limit),
                String.valueOf(window));
        return Long.valueOf(1L).equals(result);
    }

    /**
     * 检测 IP 和 账号
     * IP + 账号双维度限流，任一超限则拒绝
     * @param ip      IP
     * @param account 账号
     * @param scene   场景
     * @param ipLimit IP 限流次数
     * @param accountLimit 账号限流次数
     * @param window  时间窗口（秒）
     */
    public void checkDoubleLimit(String ip, String account, String scene, int ipLimit, int accountLimit, int window) {
        String ipKey = "rate:" + scene + ":ip:" + ip;
        String accountKey = "rate:" + scene + ":account:" + account;

        if (!checkAllowed(ipKey, ipLimit, window)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR,
                    "考虑到（ip）操作过于频繁，请等待 1小时 再试");
        }
        if (!checkAllowed(accountKey, accountLimit, window)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR,
                    "账号操作过于频繁，请等待 1小时 再试");
        }
    }

}