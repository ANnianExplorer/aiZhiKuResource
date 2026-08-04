package com.yzh.aizhikuresourcebackend.config;

import com.yzh.aizhikuresourcebackend.ai.sensitive.SensitiveWordFilter;
import com.yzh.aizhikuresourcebackend.service.SensitiveWordService;
import com.yzh.aizhikuresourcebackend.service.impl.SensitiveWordServiceImpl;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * 敏感词 Redis 配置
 * <p>
 * 监听 Redis 频道，接收敏感词热更新通知，触发敏感词过滤器重建。
 *
 * @author yzh
 * @since 2026/8/4
 */
@Configuration
public class SensitiveWordRedisConfig {

    @Resource
    private SensitiveWordFilter sensitiveWordFilter;

    @Resource
    private SensitiveWordService sensitiveWordService;

    /**
     * 创建敏感词 Redis 消息监听容器
     *
     * @param factory Redis 连接工厂
     * @return Redis 消息监听容器
     */
    // ⚠️ 审查修正：直接注册 MessageListener 函数式接口（addMessageListener 接受 lambda）。
    // 原方案用 MessageListenerAdapter 包装 lambda 是错的——适配器反射调用 delegate.handleMessage()，
    // lambda 无此方法，运行时抛 NoSuchMethodException
    @Bean("sensitiveWordContainer")
    public RedisMessageListenerContainer sensitiveWordContainer(RedisConnectionFactory factory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        container.addMessageListener(
                (message, pattern) -> sensitiveWordFilter.build(sensitiveWordService.listActiveWords()),
                new ChannelTopic(SensitiveWordServiceImpl.RELOAD_CHANNEL));
        return container;
    }
}