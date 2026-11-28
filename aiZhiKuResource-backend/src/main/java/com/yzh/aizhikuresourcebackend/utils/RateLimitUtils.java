package com.yzh.aizhikuresourcebackend.utils;

import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * Redis Lua 原子限流工具类
 *
 * <p>设计要点：
 * <ol>
 *   <li>预编译单例 {@link DefaultRedisScript}，Spring Data Redis 自动通过 SHA1 走 EVALSHA 复用，消除每次调用 new 对象的开销；</li>
 *   <li>双维度限流（IP + 账号）合并为单次 Lua 原子检查：先同时读取双键判断上限，任一超限立即拒绝且不误扣另一维度配额，
 *       双双通过才同时执行 INCR + EXPIRE；</li>
 *   <li>双键统一携带 {@code {scene}} Hash Tag，兼容 Redis Cluster 同 Slot 多键脚本约束。</li>
 * </ol>
 *
 * @author yzh
 * @since 2026/6/1
 **/
@Component
public class RateLimitUtils {

    /**
     * 单键固定窗口原子限流脚本：返回 1 = 放行，0 = 超限拒绝
     */
    private static final String RATE_LIMIT_LUA =
            """
            local key = KEYS[1]
            local limit = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local current = redis.call('INCR', key)
            if current == 1 then redis.call('EXPIRE', key, window) end
            return current <= limit and 1 or 0
            """;

    /**
     * 双维度（IP + 账号）原子限流脚本：
     * 返回 0 = 全部通过并已扣减，1 = IP 超限（未扣减账号），2 = 账号超限（未扣减 IP）
     */
    private static final String DOUBLE_RATE_LIMIT_LUA =
            """
            local ipCount = tonumber(redis.call('GET', KEYS[1]) or '0')
            local accountCount = tonumber(redis.call('GET', KEYS[2]) or '0')
            local ipLimit = tonumber(ARGV[1])
            local accountLimit = tonumber(ARGV[2])
            local window = tonumber(ARGV[3])
            if ipCount >= ipLimit then return 1 end
            if accountCount >= accountLimit then return 2 end
            if redis.call('INCR', KEYS[1]) == 1 then redis.call('EXPIRE', KEYS[1], window) end
            if redis.call('INCR', KEYS[2]) == 1 then redis.call('EXPIRE', KEYS[2], window) end
            return 0
            """;

    /** 预编译单例脚本对象（复用 SHA1） */
    private static final DefaultRedisScript<Long> SINGLE_LIMIT_SCRIPT =
            new DefaultRedisScript<>(RATE_LIMIT_LUA, Long.class);

    private static final DefaultRedisScript<Long> DOUBLE_LIMIT_SCRIPT =
            new DefaultRedisScript<>(DOUBLE_RATE_LIMIT_LUA, Long.class);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 单键固定窗口限流判断
     *
     * @param key    限流 Key（如 rate:captcha:ip:127.0.0.1）
     * @param limit  时间窗口内最大次数
     * @param window 时间窗口（秒）
     * @return true = 允许，false = 超限
     */
    public boolean checkAllowed(String key, int limit, int window) {
        Long result = stringRedisTemplate.execute(
                SINGLE_LIMIT_SCRIPT,
                Collections.singletonList(key),
                String.valueOf(limit),
                String.valueOf(window));
        return Long.valueOf(1L).equals(result);
    }

    /**
     * IP + 账号双维度原子限流，任一超限则拒绝且不消耗另一维度额度
     *
     * @param ip           可信客户端 IP
     * @param account      目标账号（手机号 / 邮箱）
     * @param scene        业务场景标识（使用 {scene} Hash Tag 保证同 Slot）
     * @param ipLimit      窗口内 IP 最大次数
     * @param accountLimit 窗口内账号最大次数
     * @param window       时间窗口（秒）
     */
    public void checkDoubleLimit(String ip, String account, String scene, int ipLimit, int accountLimit, int window) {
        String ipKey = "rate:{" + scene + "}:ip:" + ip;
        String accountKey = "rate:{" + scene + "}:account:" + account;

        Long code = stringRedisTemplate.execute(
                DOUBLE_LIMIT_SCRIPT,
                List.of(ipKey, accountKey),
                String.valueOf(ipLimit),
                String.valueOf(accountLimit),
                String.valueOf(window));

        if (Long.valueOf(1L).equals(code)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR,
                    "考虑到（ip）操作过于频繁，请等待 1小时 再试");
        }
        if (Long.valueOf(2L).equals(code)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR,
                    "账号操作过于频繁，请等待 1小时 再试");
        }
    }
}
