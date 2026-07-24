package com.yzh.aizhikuresourcebackend.manager.upload.video.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * FFmpeg 专用线程池配置
 * <p>
 * 仅在 video.mode=ffmpeg 时生效。
 * Bean 名为 "ffmpegExecutor"，返回 ThreadPoolTaskExecutor（非泛型 TaskExecutor），
 * VideoStrategyConfig 通过 @Qualifier("ffmpegExecutor") 精确注入，
 * 不干扰 Spring Boot 自动装配的 applicationTaskExecutor / taskScheduler。
 *
 * @author yzh
 * @since 2026/7/21
 */
@Configuration
public class FfmpegConfig {

    @Bean("ffmpegExecutor")
    @ConditionalOnProperty(name = "video.mode", havingValue = "ffmpeg")
    public ThreadPoolTaskExecutor ffmpegExecutor(
            @Value("${video.ffmpeg.thread-pool-size:4}") int poolSize) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor(); // ThreadPoolTaskExecutor 继承 ThreadPoolExecutor ，用于 创建线程池
        executor.setCorePoolSize(poolSize); // 核心线程数
        executor.setMaxPoolSize(poolSize); // 最大线程数
        executor.setQueueCapacity(100); // 队列容量
        executor.setThreadNamePrefix("ffmpeg-"); // 线程前缀名
        // 设置当线程池和队列都满时，新任务的处理策略。这里使用的是 CallerRunsPolicy，意味着如果无法处理任务，那么调用者线程将尝试运行它。
        // 当线程池和队列都满时，新任务将由调用者线程执行。
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize(); // 初始化线程池
        return executor;
    }
}
