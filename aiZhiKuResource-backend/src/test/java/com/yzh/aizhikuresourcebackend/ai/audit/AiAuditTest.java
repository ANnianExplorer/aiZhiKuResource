package com.yzh.aizhikuresourcebackend.ai.audit;

import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzh.aizhikuresourcebackend.ai.audit.config.AuditAgentConfig;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditAgentResult;
import com.yzh.aizhikuresourcebackend.ai.audit.utils.LenientJsonExtractor;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Set;

@SpringBootTest
@Slf4j
class AiAuditTest {

    @Resource
    private AuditAgentConfig auditAgentConfig;

    // 审查修正：ReactAgent.call() 返回 AssistantMessage（javap 确认），结构化对象需手动 JSON 解析
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final Set<String> SUGGESTIONS = Set.of("pass", "review", "block");

    @Test
    void testSemanticAuditAgent() throws Exception {
        AssistantMessage msg = auditAgentConfig.semanticAuditAgent().call(
                "标题：震惊！点击看真相",
                RunnableConfig.builder().threadId("smoke").build());

        Assertions.assertNotNull(msg);
        Assertions.assertNotNull(msg.getText(), "Agent 应返回文本");

        AuditAgentResult result = LenientJsonExtractor.parse(msg.getText(), AuditAgentResult.class, objectMapper);
        // 结构化字段校验
        Assertions.assertNotNull(result.getSuggestion(), "suggestion 不能为空");
        Assertions.assertTrue(SUGGESTIONS.contains(result.getSuggestion().toLowerCase()),
                "suggestion 应为 pass/review/block，实际: " + result.getSuggestion());
        Assertions.assertNotNull(result.getConfidence(), "confidence 不能为空");
        Assertions.assertTrue(result.getConfidence() >= 0 && result.getConfidence() <= 1,
                "confidence 应在 0~1，实际: " + result.getConfidence());
        Assertions.assertNotNull(result.getReason(), "reason 不能为空");

        log.info("Semantic Audit Agent 输出: {}", result);
        Assertions.assertTrue(result.getConfidence() > 0.5, "置信度低于阈值，请检查模型输出");
        log.info("Semantic Audit Agent 测试通过，suggestion: {}, confidence: {}", result.getSuggestion(), result.getConfidence());
    }
}
