package com.yzh.aizhikuresourcebackend.config.ai;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AI 模型 Bean 补充配置。
 *
 * - dashScopeChatModel（qwen-max）/ openAiChatModel（DeepSeek）由 starter 自动配置创建，
 *   yml 的 spring.ai.dashscope.chat.options / spring.ai.openai.chat.options 驱动，本类不再重复定义；
 * - 本类只补充 starter 无法提供的第二个 DashScope 模型：visionChatModel（qwen3-vl 多模态降级通道）；
 * - 注入约定：全部显式 @Qualifier（三个 ChatModel Bean 并存，无 @Primary）。
 *
 * @author yzh
 * @since 2026/8/4
 */
@Configuration
public class AiModelConfig {

    @Value("${spring.ai.dashscope.api-key}")
    private String dashScopeApiKey;

    @Value("${aizhiku.ai.audit.qwen-vl-model}")
    private String qwenVlModel;

    /**
     * 多模态降级通道：qwen3-vl-plus (IMS熔断/失败时看图审核)
     */
    @Bean("visionChatModel")
    public ChatModel visionChatModel() {
        DashScopeApi api = DashScopeApi.builder()
                .apiKey(dashScopeApiKey)
                .build();
        return DashScopeChatModel.builder()
                .dashScopeApi(api)
                .defaultOptions(
                        DashScopeChatOptions.builder()
                                .model(qwenVlModel)
                                .temperature(0.1)
                                .multiModel(true)  // ⚠️ 视觉模型必须开多模态，否则 HTTP 400（1.1.2.x 字段名以 IDE 提示为准）
                                .build()
                )
                .build();
    }

}