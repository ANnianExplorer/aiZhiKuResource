package com.yzh.aizhikuresourcebackend.ai.audit.config;

import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.agent.hook.modelcalllimit.ModelCallLimitHook;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditAgentResult;
import com.yzh.aizhikuresourcebackend.ai.audit.tool.ImageModerateTool;
import com.yzh.aizhikuresourcebackend.ai.audit.tool.SensitiveWordTool;
import jakarta.annotation.Resource;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 审核多 Agent 代理 Bean 配置
 *
 * @author yzh
 * @since 2026/8/5
 */
@Configuration
public class AuditAgentConfig {

    @Resource
    @Qualifier("dashScopeChatModel")   // 自动配置 Bean 名；字段名 auditChatModel 保留语义
    private ChatModel auditChatModel;

    /**
     * 2026-08-04 修正：决策 Agent 改用 DeepSeek 打破同源偏见——三子 Agent 全部用 qwen-max 打分后，
     * 若决策 Agent 也是同一模型汇总，会把"qwen-max 对某类内容的天然偏好"放大 4 次。
     * DeepSeek（openAiChatModel）通过 spring-ai openai starter 自动配置，temp 在 yml 覆盖为 0.2（低随机性做决策）。
     */
    @Resource
    @Qualifier("openAiChatModel")
    private ChatModel decisionChatModel;

    @Resource
    private ImageModerateTool imageModerateTool;

    @Resource
    private SensitiveWordTool sensitiveWordTool;

    @Value("${aizhiku.ai.audit.auto-approve-threshold:0.9}")
    private double autoApproveThreshold;

    // 调研修正：工具注册方式——工具类加 build() 方法返回 MethodToolCallbackProvider
    // （@Tool 注解 + CGLIB 代理场景下必须显式包装，否则报 "No @Tool annotated methods found"）

    /**
     * 子 Agent 1：内容安全（NSFW / 广告 / 暴恐）—— 腾讯云 IMS 工具
     */
    @Bean("contentSafetyAgent")
    public ReactAgent contentSafetyAgent() {
        return ReactAgent.builder()
                .name("content_safety_agent")
                .model(auditChatModel)
                .instruction(
                        """
                        你是内容安全检测助手。
                        有视频采样帧时使用 check_video_frames 批量检测全部帧，其他图片使用 check_image_content。
                        检测 NSFW、广告引流、暴恐等违规内容。帧检测不完整时应给出 Review，明确 Block 优先。
                        综合工具返回的 suggestion 和 score，给出最终判断。
                        按输出格式要求返回结构化结果（suggestion 取值 Pass/Block/Review，confidence 0.0~1.0，附 reason；metadata 用 JSON 对象描述违规标签 label 与分数 score）。
                        ⚠️ instruction 会经 ST4 模板渲染：禁止出现左花括号、方括号等模板特殊字符（历史事故：JSON 字面量示例导致模板渲染异常，3 子 Agent 全部降级转人工）。
                        """
                )
                .methodTools(imageModerateTool) // .methodTools(bean) 而非 .tools(build())，避免 CGLIB 代理解包失败
                .outputType(AuditAgentResult.class)
                .saver(new MemorySaver()) // 内存保存，供决策 Agent 汇总
                // .hooks ：钩子函数，在Agent执行过程中触发，可用于限制模型调用次数、记录日志等
                .hooks(ModelCallLimitHook.builder().runLimit(3).build()) // 限制模型调用次数，避免无限循环
                .build();
    }

    /**
     * 子 Agent 2：语义合规（标题党 / 广告引流 / 违禁信息 / 敏感词）
     */
    @Bean("semanticAuditAgent")
    public ReactAgent semanticAuditAgent() {
        return ReactAgent.builder()
                .name("semantic_audit_agent")
                .model(auditChatModel)
                .instruction("""
                        你是语义合规检测助手。
                        分析资源标题和描述是否存在：标题党（夸大/欺骗性描述）、广告引流（含联系方式/促销文案）、
                        违禁信息（政治/宗教敏感）、虚假信息（与资源内容明显不符）。
                        同时调用 check_sensitive_words 工具检查敏感词。
                        按输出格式要求返回结构化结果（suggestion 取值 Pass/Block/Review，confidence 0.0~1.0，附 reason；metadata 用 JSON 对象列出命中的敏感词 sensitiveWords 数组）。
                        """)
                .methodTools(sensitiveWordTool)   // 审查修正：.methodTools(bean) 而非 .tools(build())——DD_Rag 验证模式
                .outputType(AuditAgentResult.class)
                .saver(new MemorySaver())
                .hooks(ModelCallLimitHook.builder().runLimit(3).build())
                .build();
    }

    /**
     * 子 Agent 3：元信息核查（分类/标签准确性、描述质量）—— 纯推理不挂工具
     */
    @Bean("metaCheckAgent")
    public ReactAgent metaCheckAgent() {
        return ReactAgent.builder()
                .name("meta_check_agent")
                .model(auditChatModel)
                .instruction("""
                        你是资源元信息核查助手。
                        根据资源的标题、描述、分类名称、标签列表，判断：
                        1. 分类是否与资源内容匹配（严重不符 → Block，稍有偏差 → Review）
                        2. 标签是否准确、是否含无关/恶意标签
                        3. 描述质量是否过低（如全是符号、乱码）
                        按输出格式要求返回结构化结果（suggestion 取值 Pass/Block/Review，confidence 0.0~1.0，
                        附 reason；metadata 用 JSON 对象列出发现的问题 issues 数组）。
                        """)
                .outputType(AuditAgentResult.class)
                .saver(new MemorySaver())
                .hooks(ModelCallLimitHook.builder().runLimit(2).build())
                .build();
    }

    /**
     * 决策 Agent：汇总三维结论输出最终裁决（不挂工具，纯推理）
     * 2026-08-04 修正：使用 decisionChatModel（DeepSeek）替代 auditChatModel（qwen-max），打破同源偏见
     */
    @Bean("decisionAgent")
    public ReactAgent decisionAgent() {
        String instruction = """
              你是内容审核裁决助手。
              裁决规则：
              1. 任一维度 Block 且 confidence ≥ %s → finalVerdict = "auto_reject"
              2. 全部维度 Pass 且平均 confidence ≥ %s → finalVerdict = "auto_approve"
              3. 其他情形 → finalVerdict = "escalate"
              综合考虑整体语境，不要机械应用规则（如含暴力但具新闻价值 → escalate）。
              按输出格式要求返回结构化结果（finalVerdict 取值 auto_approve/auto_reject/escalate，confidence 0.0~1.0，reason 为给人工审核员的摘要，riskPoints 列主要风险点）。
             """.formatted(autoApproveThreshold, autoApproveThreshold);
        return ReactAgent.builder()
                .name("decision_agent")
                .model(decisionChatModel)   //  从 auditChatModel 换为 decisionChatModel（DeepSeek）
                .instruction(instruction)
                .saver(new MemorySaver())
                .hooks(ModelCallLimitHook.builder().runLimit(2).build())
                .build();
    }
}
