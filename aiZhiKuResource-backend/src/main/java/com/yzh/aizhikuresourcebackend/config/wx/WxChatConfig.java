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

    // ═══════════════ 模板消息（审核通知推送） ═══════════════

    /**
     * 审核通知模板消息ID
     * 测试号：在测试号后台"模板消息接口"→"新增测试模板"中选用，系统自动分配
     * 正式号：在公众号后台→功能→模板消息中申请，审核通过后获得
     */
    private String templateNotifyId;

    /**
     * 模板消息点击后跳转的前端域名前缀（如 https://your-domain.com）
     * 测试号阶段可用内网穿透域名（ngrok），正式上线替换为正式域名
     * 注意：末尾不要带斜杠，代码中会自行拼接资源路径
     */
    private String pushUrlBase;

}
