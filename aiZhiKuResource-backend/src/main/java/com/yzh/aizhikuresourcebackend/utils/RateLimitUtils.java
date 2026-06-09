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