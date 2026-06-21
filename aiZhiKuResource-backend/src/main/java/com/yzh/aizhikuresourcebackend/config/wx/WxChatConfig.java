package com.yzh.aizhikuresourcebackend.config.wx;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 微信配置类（手动设置）
 *
 * @author yzh
 * @since 2026/6/20
 **/
@Configuration
@ConfigurationProperties(prefix = "wechat.mp")
@Data
public class WxChatConfig {

    /**
     * 微信公众号appId
     */
    private String appId;

    /**
     * 微信公众号appSecret
     */
    private String appSecret;

    /**
     * 微信公众号token
     */
    private String token;

    /**
     * 是否 Mock
     */
    private boolean mockEnabled;

    /**
     * 公众号原始ID（gh_xxx）
     * 用于回复消息时的 FromUserName 字段
     */
    private String rawId;

}
