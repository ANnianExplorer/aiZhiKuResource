package com.yzh.aizhikuresourcebackend.config.ai;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AI 审核自定义配置（application.yml 的 aizhiku.ai.* 段）。
 * ⚠️ 只绑 aizhiku.ai 前缀；模型密钥/默认模型由 spring.ai.* 段（starter 自动配置）管理，不在此重复建模。
 *
 * @author yzh
 * @since 2026/8/4
 */
@Data
@Component
@ConfigurationProperties(prefix = "aizhiku.ai")
public class AiAuditProperties {
    private Audit audit = new Audit();
    private Ims ims = new Ims();

    @Data
    public static class Audit {
        private String qwenVlModel;
        private int auditTimeoutSeconds = 20;
        private double autoApproveThreshold = 0.9;
        private double autoRejectThreshold = 0.9;
    }

    @Data
    public static class Ims {
        private boolean enabled = true;
        private String secretId;
        private String secretKey;
        private String region = "ap-shanghai";
        private int circuitBreakerCount = 5;
        private int circuitBreakerSeconds = 30;
    }
}