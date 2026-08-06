package com.yzh.aizhikuresourcebackend.ai.audit.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;   // ⚠️ 审查修正：缺此 import，CallerRunsPolicy 无法编译

/**
 * 创建审核线程池
 *
 * @author yzh
 * @since 2026/8/5
 */
@Configuration
@EnableAsync
public class AuditExecutorConfig {

    /**
     * 审核线程池：3 子 Agent 并行 + 决策 Agent + 降级路径。
     * 拒绝策略 CallerRunsPolicy（与项目 notificationExecutor 一致，队列满不丢任务）
     */
    @Bean("aiAuditExecutor")
    public Executor auditExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("aiAudit-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }


    /**
     * Layer 0 内容安全轻扫专用线程池
     * 与 auditExecutor 分离：Layer 0 密集（每次上传都触发）但单次快（<3s），Layer 2 稀疏但慢（~15s+）
     */
    @Bean("contentSafetyExecutor")
    public ThreadPoolTaskExecutor contentSafetyExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(8);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("uploadContent-safety-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}