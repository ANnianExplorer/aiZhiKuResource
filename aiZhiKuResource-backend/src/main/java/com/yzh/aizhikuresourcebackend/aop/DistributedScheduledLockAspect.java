package com.yzh.aizhikuresourcebackend.aop;

import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * 分布式定时任务锁切面  用于保证定时任务的运行互斥，避免重复执行。
 * <p>
 * 拦截所有标注了 {@link DistributedScheduledLock} 的方法，
 * 在执行前尝试获取 Redisson 分布式锁，抢不到直接跳过本次执行（不阻塞、不报错）。
 * <p>
 * Redis key 格式：{@code aiZhiKu:schedule:lock:{key}}，与项目 Redis key 命名规范保持一致。
 *
 * @author yzh
 * @since 2026/7/30
 */
@Aspect
@Component
@Slf4j
public class DistributedScheduledLockAspect {

    private static final String LOCK_PREFIX = "aiZhiKu:schedule:lock:";

    @Resource
    private RedissonClient redissonClient;

    /**
     * 拦截所有标注了 {@link DistributedScheduledLock} 的方法，
     *
     * @ Around 注解表示环绕通知，拦截方法执行前后都可以进行处理。
     * ProceedingJoinPoint: 表示被拦截的方法，可以通过 joinPoint.getArgs() 获取方法的参数，通过 joinPoint.proceed() 继续执行被拦截的方法。
     * @param joinPoint 切点
     * @return 方法执行结果
     * @throws Throwable 方法执行异常
     */
    @Around("@annotation(com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        // 1. 获取锁的参数
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        // 获取方法对象
        Method method = signature.getMethod();
        // 获取方法上的注解对象
        DistributedScheduledLock annotation = method.getAnnotation(DistributedScheduledLock.class);

        // 2. 设置锁
        String lockKey = LOCK_PREFIX + annotation.key(); // annotation.key() 获取锁的业务标识: 如 "tag:rebuildSet"
        RLock lock = redissonClient.getLock(lockKey);

        // tryLock(waitTime=0, leaseTime) —— 抢不到锁立即放弃，不阻塞等待。
        // 抢到锁之后 设置 leaseTime 作为兜底：即使实例宕机导致 unlock() 没有执行，锁也会在 leaseTime 后自动释放，避免死锁。
        boolean acquired = lock.tryLock(0, annotation.leaseSeconds(), TimeUnit.SECONDS);
        if (!acquired) {
            // 抢不到锁，直接跳过本次定时任务执行
            log.info("[定时任务跳过] {} 分布式锁被其他实例持有，本次跳过执行 (key={})",
                    method.getName(), lockKey);
            return null;
        }

        // 3. 锁成功，执行方法
        long startTime = System.currentTimeMillis();
        try {
            log.info("[定时任务开始] {} (已获取分布式锁 (key={})", method.getName(), lockKey);
            return joinPoint.proceed();
        } finally {
            // 4. 释放锁
            // 只有持有锁的实例才能释放锁，避免误释放其他实例的锁（长任务 leaseSeconds 自动过期的场景）
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
            log.info("[定时任务结束] {} (已释放分布式锁 (key={})，耗时={}ms)",
                    method.getName(), lockKey, System.currentTimeMillis() - startTime);
        }
    }

}