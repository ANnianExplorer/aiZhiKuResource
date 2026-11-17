package com.yzh.aizhikuresourcebackend.manager.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeRateLimitAlgorithm;
import com.yzh.aizhikuresourcebackend.utils.RateLimitUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * 固定窗口限流策略。
 *
 * <p>复用现有 {@link RateLimitUtils} 的 INCR + EXPIRE Lua，不复制脚本；
 * 保留它是为了和滑动窗口做压测对照，以及 Redis 版本/兼容性回退。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
public class FixedWindowLikeRateLimitStrategy implements LikeRateLimitStrategy {

    @Resource
    private RateLimitUtils rateLimitUtils;

    @Override
    public LikeRateLimitAlgorithm supportAlgorithm() {
        return LikeRateLimitAlgorithm.FIXED;
    }

    @Override
    public boolean tryAcquire(String key, int limit, int windowSeconds, String member) {
        // member 是滑动窗口的成员标识，固定窗口只需要一个 String counter。
        return rateLimitUtils.checkAllowed(key, limit, windowSeconds);
    }
}
