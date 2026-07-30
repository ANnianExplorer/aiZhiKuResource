package com.yzh.aizhikuresourcebackend.annotation;

import java.lang.annotation.*;

/**
 * 分布式定时任务锁注解
 * <p>
 * 用于标注在 {@code @Scheduled} 方法上，确保集群多实例部署时同一时刻只有一个实例执行该任务。
 * 底层基于 Redisson 分布式锁实现：tryLock(0, leaseSeconds) —— 抢不到锁立即放弃，不阻塞等待。
 *
 * @author yzh
 * @since 2026/7/30
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DistributedScheduledLock {

    /**
     * 锁的业务标识（用于拼接 Redis key），建议使用方法语义名，如 "tag:rebuildSet"
     */
    String key();

    /**
     * 锁的最长持有时间（秒），需要 >= 任务实际执行耗时的 P99，避免任务未跑完锁就被释放
     * 默认 300 秒（5 分钟），如果任务耗时较长（如视频重试）应显式调大
     */
    long leaseSeconds() default 300;
}