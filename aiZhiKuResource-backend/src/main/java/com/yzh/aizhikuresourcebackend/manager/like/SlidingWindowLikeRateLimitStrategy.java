package com.yzh.aizhikuresourcebackend.manager.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeRateLimitAlgorithm;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;

/**
 * 滑动窗口限流策略。
 *
 * <p>用 ZSET 保存窗口内已放行请求的时间戳：先删除窗口外的 member，
 * 再数当前 member；只有放行才写入。相比固定窗口，它消除“窗口边界
 * 2 倍突发”，代价是每条命令多一次 ZSET 读写。
 *
 * <p>只把放行请求写入 ZSET：被拒请求不增长内存；member 由
 * {@link LikeAdmission} 每次请求生成，不能用 requestId，否则同一
 * requestId 重放不会增加 ZCARD，等于绕过限流。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
public class SlidingWindowLikeRateLimitStrategy implements LikeRateLimitStrategy {

    /**
     * 原子滑动窗口脚本。
     *
     * <p>ARGV[1]=limit，ARGV[2]=windowMillis，ARGV[3]=当前毫秒，ARGV[4]=member。
     * 时间由 Java 传入：Redis 5.0.14 的 Lua TIME 在脚本复制场景有兼容性顾虑，
     * 多实例部署时用 NTP 对齐即可。
     */
    private static final DefaultRedisScript<Long> SLIDING_WINDOW_SCRIPT = new DefaultRedisScript<>("""
            local key = KEYS[1]
            local limit = tonumber(ARGV[1])
            local windowMillis = tonumber(ARGV[2])
            local now = tonumber(ARGV[3])
            local member = ARGV[4]
            local minScore = now - windowMillis
            redis.call('ZREMRANGEBYSCORE', key, '-inf', minScore)
            local count = redis.call('ZCARD', key)
            if count >= limit then
              return 0
            end
            redis.call('ZADD', key, now, member)
            redis.call('PEXPIRE', key, windowMillis)
            return 1
            """, Long.class);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public LikeRateLimitAlgorithm supportAlgorithm() {
        return LikeRateLimitAlgorithm.SLIDING;
    }

    @Override
    public boolean tryAcquire(String key, int limit, int windowSeconds, String member) {
        if (limit <= 0) {
            return false;
        }
        long windowMillis = Math.max(1L, windowSeconds * 1000L);
        long now = System.currentTimeMillis();
        Long result = stringRedisTemplate.execute(SLIDING_WINDOW_SCRIPT,
                Collections.singletonList(key),
                String.valueOf(limit),
                String.valueOf(windowMillis),
                String.valueOf(now),
                member);
        return Long.valueOf(1L).equals(result);
    }
}
