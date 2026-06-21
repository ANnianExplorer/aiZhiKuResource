package com.yzh.aizhikuresourcebackend.config.wx;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.api.impl.WxMpServiceImpl;
import me.chanjar.weixin.mp.config.impl.WxMpDefaultConfigImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 通过 WxJava SDK 集成微信公众平台（公众号）功能的核心配置类。
 * 负责创建和配置 WxMpService Bean，提供微信公众平台 API 的访问入口。
 */
@Configuration
@Slf4j
public class WxMpConfig {

    @Resource
    private WxChatConfig wxChatConfig;

    /**
     * WxJava 公众号服务（核心 Bean）
     */
    @Bean
    public WxMpService wxMpService() {
        WxMpService service = new WxMpServiceImpl();

        WxMpDefaultConfigImpl config = new WxMpDefaultConfigImpl();

        // 使用 Redis 存储 accessToken（多实例共享）
        // WxMpRedisConfigImpl config = new WxMpRedisConfigImpl(jedisPool);

        config.setAppId(wxChatConfig.getAppId());
        config.setSecret(wxChatConfig.getAppSecret());
        config.setToken(wxChatConfig.getToken());

        // WxJava 内置 token 存储（默认内存，可配置 Redis）
        // 如需分布式部署，替换为 WxMpRedisConfigImpl
        service.setWxMpConfigStorage(config);

        log.info("WxMpService 初始化完成: appId={}", wxChatConfig.getAppId());
        return service;
    }
}