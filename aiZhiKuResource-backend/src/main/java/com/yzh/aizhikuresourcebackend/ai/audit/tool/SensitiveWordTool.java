package com.yzh.aizhikuresourcebackend.ai.audit.tool;

import com.yzh.aizhikuresourcebackend.ai.sensitive.SensitiveWordFilter;
import jakarta.annotation.Resource;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 敏感词工具：供语义 Agent 调用
 * <p>
 *     该工具用于检测文本中是否包含敏感词，返回命中的敏感词列表。
 * ⚠️ 审查修正：工具注册改为 DD_Rag 验证过的 `.methodTools(bean)` 模式——
 *     SAA 框架内部自动处理 CGLIB 代理解包，无需 build()/MethodToolCallbackProvider 包装（避免 "No @Tool annotated methods found" 的同时简化代码）
 *
 * @author yzh
 * @since 2026/8/5
 */
@Component
public class SensitiveWordTool {

    @Resource
    private SensitiveWordFilter sensitiveWordFilter;

    /**
     * 检查文本是否包含敏感词
     *
     * @param text 要检查的文本
     * @return 命中的敏感词列表
     */
    @Tool(description = "检查文本是否包含敏感词，返回命中列表")
    public List<String> checkSensitiveWords(@ToolParam(description = "要检查的文本") String text) {
        return sensitiveWordFilter.scan(text);
    }
}