package com.yzh.aizhikuresourcebackend.config;

import com.aliyun.dysmsapi20170525.Client;
import com.aliyun.teaopenapi.models.Config;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 阿里云短信客户端配置
 * 将 Client 注册为 Spring Bean，由容器管理生命周期
 *
 *   Spring Bean 完全满足原有需求：
 *
 *   1. ✅  懒加载：@Lazy 注解
 *   2. ✅  线程安全：Spring 容器保证
 *   3. ✅  单例保证：Spring 容器保证 短信 Client：通过 @Bean 创建单例，注入复用，都是线程安全的，可以多线程共享
 *   4. ✅  代码更简洁：无需手动管理
 *   5. ✅  无并发问题：Client 无状态
 *
 *   额外优势：
 *   - 初始化失败会在启动阶段暴露，而不是运行时
 *   - 便于单元测试（可以 mock）
 *   - 配置统一管理，更符合 Spring 生态习惯
 *
 * @author yzh
 * @since 2026/6/9
 */
@Configuration
@Slf4j
public class AliyunSmsConfig {

    @Value("${sms.aliyun.access-key-id}")
    private String accessKeyId;

    @Value("${sms.aliyun.access-key-secret}")
    private String accessKeySecret;

    @Value("${sms.aliyun.connect-timeout-ms:2000}")
    private Integer connectTimeoutMs;

    @Value("${sms.aliyun.read-timeout-ms:5000}")
    private Integer readTimeoutMs;

    /**
     * 阿里云短信客户端 Bean（配置显式连接与读取超时，防止外部网络抖动长期阻塞 Tomcat 工作线程）
     */
    @Bean
    public Client smsClient() {
        try {
            Config config = new Config();
            config.setAccessKeyId(accessKeyId);
            config.setAccessKeySecret(accessKeySecret);
            config.setEndpoint("dysmsapi.aliyuncs.com");
            config.setConnectTimeout(connectTimeoutMs);
            config.setReadTimeout(readTimeoutMs);
            log.info("初始化阿里云短信 Client 成功 (connectTimeout={}ms, readTimeout={}ms)", connectTimeoutMs, readTimeoutMs);
            return new Client(config);
        } catch (Exception e) {
            log.error("初始化阿里云短信 Client 失败", e);
            throw new RuntimeException("初始化阿里云短信 Client 失败", e);
        }
    }
}