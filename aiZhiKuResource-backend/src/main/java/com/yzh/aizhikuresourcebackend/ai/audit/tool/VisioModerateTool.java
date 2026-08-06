package com.yzh.aizhikuresourcebackend.ai.audit.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzh.aizhikuresourcebackend.ai.audit.utils.LenientJsonExtractor;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

/**
 * 视觉审核降级通道：IMS 熔断时用 qwen3-vl-plus 看图审核
 *
 * @author yzh
 * @since 2026/8/5
 */
@Component
@Slf4j
public class VisioModerateTool {

    @Resource
    @Qualifier("visionChatModel")
    private ChatModel visionChatModel;

    // 降级通道的职责是保证输出结构——IMS
    // 挂了已是异常态，降级通道不能再引入第二重不确定性。归一化后只有两种确定结果：干净 JSON 或固定兜底 JSON
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 返回与 ImageModerateTool.checkImageContent 相同结构的 JSON 字符串 */
    public String checkImageContent(String imageUrl) throws URISyntaxException {
        Media imageMedia = Media.builder()
                .mimeType(MimeTypeUtils.IMAGE_JPEG)
                .data(new URI(imageUrl))
                .build();
        UserMessage message = UserMessage.builder()
                .text("判断这张图片是否包含 NSFW/广告/暴恐等违规内容，只返回 JSON："
                        + "{\"suggestion\":\"Pass/Review/Block\",\"score\":0.0~1.0,\"label\":\"违规标签\"}")
                .media(List.of(imageMedia))
                .build();
        // ⚠️ 多模态配置在 AiModelConfig.visionChatModel 的 defaultOptions 里（multiModel=true + qwen3-vl-plus），
        // 调用点直接 call(new Prompt(message)) 即可，不要重复传 options 或硬编码模型名
        ChatResponse response = visionChatModel.call(new Prompt(message));
        String text = response.getResult().getOutput().getText();
        try {
            // 1. 三级提取（复用项目已有的 LenientJsonExtractor：直接解析 → 剥 fence → 正则平衡括号）
            JsonNode node = LenientJsonExtractor.parse(text, JsonNode.class, objectMapper);
            return node.toString();                        // 归一化后的干净 JSON
        } catch (Exception e) {
            // 2. 提取失败 → 返回固定的可解析兜底 JSON（不把垃圾文本传给 agent）
            log.warn("[Audit] qwen-vl 输出非 JSON，返回兜底 Review: {}", text);
            return "{\"suggestion\":\"Review\",\"score\":0.0,\"label\":\"VisionUnavailable\"}";
        }
    }
}