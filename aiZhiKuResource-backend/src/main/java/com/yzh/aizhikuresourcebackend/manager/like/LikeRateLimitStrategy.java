package com.yzh.aizhikuresourcebackend.manager.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeRateLimitAlgorithm;

/**
 * 点赞写命令限流策略。
 *
 * <p>与 {@code LikeWriteStrategy} 同一扩展方式：新增算法只加一个实现 Bean，
 * {@link LikeAdmission} 按配置查找，不在准入逻辑里堆 if/else。
 *
 * <p>策略只回答“这次请求是否放行”，不负责抛业务异常、不负责指标；
 * 限流维度（用户/IP）和异常降级统一由 {@link LikeAdmission} 处理。
 *
 * @author yzh
 * @since 2026/11/17
 */
public interface LikeRateLimitStrategy {

    /**
     * 本策略对应的算法。
     *
     * @return 限流算法
     */
    LikeRateLimitAlgorithm supportAlgorithm();

    /**
     * 尝试获取一个限流令牌。
     *
     * @param key           限流 key（已按算法区分，避免 String/ZSET 类型冲突）
     * @param limit         窗口内最大放行数
     * @param windowSeconds 窗口长度（秒）
     * @param member        本次请求的唯一标识；固定窗口忽略，滑动窗口用作 ZSET member
     * @return true=放行；false=超限
     */
    boolean tryAcquire(String key, int limit, int windowSeconds, String member);
}
