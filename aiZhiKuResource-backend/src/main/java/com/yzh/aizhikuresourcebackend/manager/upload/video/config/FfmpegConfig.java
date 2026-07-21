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
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(poolSize);
        executor.setMaxPoolSize(poolSize);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("ffmpeg-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}
