package com.yzh.aizhikuresourcebackend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步任务线程池
 *
 * @author yzh
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    /**
     * 微信推送 + 通知处理专用线程池
     * <p>
     * 不用 Spring 默认 SimpleAsyncTaskExecutor 的原因：
     * 后者每次 new 线程、无上限、无队列，有 OOM 风险
     */
    @Bean("notificationExecutor")
    public Executor notificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(5);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("wx-push-");
        // 队列满 + 线程满 → 调用线程兜底执行（不丢任务）
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setKeepAliveSeconds(60);
        executor.setAllowCoreThreadTimeOut(true);
        executor.initialize();
        return executor;
    }
}