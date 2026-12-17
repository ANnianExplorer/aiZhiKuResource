package com.yzh.aizhikuresourcebackend.ai.audit;

import cn.hutool.core.util.StrUtil;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditAgentResult;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditContext;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditDecision;
import com.yzh.aizhikuresourcebackend.ai.audit.utils.LenientJsonExtractor;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditSuggestionEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditFinalVerdictEnum;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

/**
 * AI 多 Agent 审核编排器
 * <p>
 * 并行 3 子 Agent → 决策 Agent → Java 执行层
 * 降级规则：单 Agent 超时/异常 → 该维度 Review(0.5)；失败 ≥2/3 → 直接 escalate（不调决策）
 *
 * @author yzh
 * @since 2026/8/5
 */
@Service
@Slf4j
public class MultiAgentAuditOrchestrator {

    // AI Agent 超时 阈值 (秒)——超过该时间，单 Agent 直接降级为 Review(0.5)
    @Value("${aizhiku.ai.audit.audit-timeout-seconds}")
    private int timeoutSeconds;
    @Resource
    @Qualifier("contentSafetyAgent")
    private ReactAgent contentSafetyAgent;
    @Resource
    @Qualifier("semanticAuditAgent")
    private ReactAgent semanticAuditAgent;
    @Resource
    @Qualifier("metaCheckAgent")
    private ReactAgent metaCheckAgent;
    @Resource
    @Qualifier("decisionAgent")
    private ReactAgent decisionAgent;
    @Resource
    private AuditDecisionService auditDecisionService;
    @Resource
    private ObjectMapper objectMapper;
    /**
     * 审查修正：注入 auditExecutor（Task 8 定义），供内部 supplyAsync 显式指定线程池
     */
    @Resource(name = "aiAuditExecutor")
    private Executor auditExecutor;

    // 锁 key 统一 "aiZhiKu:ai:audit:lock:"（显式标明是锁，与 aiZhiKu:wf:create: 前缀风格一致、互不冲突）
    private static final String AUDIT_LOCK_PREFIX = "aiZhiKu:ai:audit:lock:";

    @Resource
    private RedissonClient redissonClient;

    /**
     * 异步审核入口（上传/申请共享后调用，不阻塞主流程）。
     * 审查修正：必须由外部 Bean 注入调用（@Async 走 Spring 代理），类内部 this.auditAsync() 调用 @Async 不生效。
     * 审查修正：内部 supplyAsync 显式传 auditExecutor——无参版本走 ForkJoinPool.commonPool()，
     * 三子 Agent 实际并行在线程池之外，@Async 线程被浪费且线程语义混乱。
     *
     * @param bizType 业务类型 （三类资源：image/document/video）
     * @param bizId   业务 ID （资源 ID）
     * @param context 审核上下文
     */
    @Async("aiAuditExecutor")
    public void auditAsync(String bizType, Long bizId, AuditContext context) {
        log.info("[aiAudit] Start Multi-Agent Audit: bizType={}, bizId={}", bizType, bizId);

        RLock lock = redissonClient.getLock(AUDIT_LOCK_PREFIX + bizType + ":" + bizId);
        // ⚠️ 审查修正：leaseTime 从 60s 放宽到 130s（= 3 子 Agent 各 20s 超时 + 决策 + 执行 + 余量；
        //   原 60s 在三子 Agent 全超时 + 降级处理的极端情况下会提前释放锁导致并发重入）
        try {
            if (!lock.tryLock(0, 130, TimeUnit.SECONDS)) {
                log.info("AI 审核锁被占用，跳过: bizType={}, bizId={}", bizType, bizId);
                return;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        try {
            String prompt = buildPrompt(context); // 构建 Prompt
            // 1. 第一层：三子Agent 并行执行（同一个 aiAuditExecutor 线程池）
            // 通过 CompletableFuture.supplyAsync 显式指定线程池
            CompletableFuture<AuditAgentResult> safetyF =
                    CompletableFuture.supplyAsync(() -> callAgent(contentSafetyAgent, buildSafetyPrompt(context, prompt), bizType, bizId), auditExecutor);
            CompletableFuture<AuditAgentResult> semanticF =
                    CompletableFuture.supplyAsync(() -> callAgent(semanticAuditAgent, prompt, bizType, bizId), auditExecutor);
            CompletableFuture<AuditAgentResult> metaF =
                    CompletableFuture.supplyAsync(() -> callAgent(metaCheckAgent, prompt, bizType, bizId), auditExecutor);

            // 通过 stream 获取结果，超时或异常则降级为 Review(0.5)
            // 审查修正：按 index 对应 agent 名，超时 fallback 必须带 agentName + 日志带耗时（2026-08-07 事故：3 Agent 全失败但日志无 agent 维度信息，靠反编译才定位）
            String[] agentNames = { contentSafetyAgent.name(), semanticAuditAgent.name(), metaCheckAgent.name() };
            List<CompletableFuture<AuditAgentResult>> futures = List.of(safetyF, semanticF, metaF);
            List<AuditAgentResult> subResults = IntStream.range(0, futures.size())
                    .mapToObj(i -> {
                        String agentName = agentNames[i];
                        CompletableFuture<AuditAgentResult> future = futures.get(i);
                        long t0 = System.currentTimeMillis();
                        try {
                            // 获取结果，超时则降级为 Review(0.5)
                            return future.get(timeoutSeconds, TimeUnit.SECONDS);
                        } catch (Exception e) {
                            log.warn("[aiAudit] Agent {} 执行失败（{}ms）: {}", agentName,
                                    System.currentTimeMillis() - t0, e.getMessage());
                            AuditAgentResult fallback = new AuditAgentResult();
                            fallback.setAgentName(agentName);
                            fallback.setSuggestion(AiAuditSuggestionEnum.REVIEW.getValue());
                            fallback.setConfidence(0.5);
                            fallback.setReason("Agent 执行异常，需人工核查: " + e.getMessage());
                            fallback.setFailed(true);
                            return fallback;
                        }
                    }).toList();

            // 定义失败阈值，超过则 escalate
            long failedCount = subResults.stream().filter(AuditAgentResult::isFailed).count();
            if (context.getExtraFrameUrls() != null && subResults.get(0).isFailed()) {
                AuditDecision manual = new AuditDecision();
                manual.setFinalVerdict(AiAuditFinalVerdictEnum.ESCALATE.getValue());
                manual.setReason("视频安全检测失败，需人工复核");
                manual.setConfidence(0d);
                auditDecisionService.execute(bizType, bizId, context, subResults, manual);
                return;
            }
            if (failedCount >= 2) {
                // 失败 ≥ 2/3：不调决策，直接转人工
                log.warn("[aiAudit] 子 Agent 失败 {} 个，直接转人工: bizType={}, bizId={}", failedCount, bizType, bizId);
                // 审查修正：传有意义的 String 而非 List 对象（escalateOnError 第三参拼接进摘要，传 List 只会得到 toString）
                auditDecisionService.escalateOnError(bizType, bizId,
                        "子 Agent 失败 " + failedCount + " 个（超时/异常），直接转人工");
                return;
            }
            
            // 2. 第二层：决策 Agent 汇总三子 Agent 结果
            String decisionPrompt = buildDecisionPrompt(context, subResults);
            AuditDecision decision = callDecisionAgent(decisionPrompt, bizId);

            // 3. 第三层：Java 执行层
            auditDecisionService.execute(bizType, bizId, context, subResults, decision);

            log.info("[aiAudit] complete: bizType={}, bizId={}, verdict={}, confidence={}",
                    bizType, bizId, decision.getFinalVerdict(), decision.getConfidence());
        } catch (Exception e) {
            log.error("[aiAudit] system error, need escalate: bizType={}, bizId={}", bizType, bizId, e);
            auditDecisionService.escalateOnError(bizType, bizId, e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    /**
     * 调用决策 Agent，返回结构化结果。
     *
     * @param decisionPrompt 决策 Prompt
     * @param bizId          业务 ID
     * @return 结构化结果
     */
    private AuditDecision callDecisionAgent(String decisionPrompt, Long bizId) throws GraphRunnerException {
        String text = decisionAgent.call(decisionPrompt,
                RunnableConfig.builder().threadId("audit_decision_" + bizId).build()).getText();
        // LenientJsonExtractor 三级降级解析（fence/前后文本容忍）
        return LenientJsonExtractor.parse(text, AuditDecision.class, objectMapper);
    }

    /**
     * 构建决策 Prompt
     *
     * @param context 上下文
     * @param subResults 子结果列表
     * @return Prompt
     */
    private String buildDecisionPrompt(AuditContext context, List<AuditAgentResult> subResults) {
        // 序列化三维结果给决策 Agent；含 metadata 原始证据
        try {
            return "以下是三个维度的审核结论：\n" + objectMapper.writeValueAsString(subResults)
                    + "\n请给出最终裁决。";
        } catch (Exception e) {
            return "以下是三个维度的审核结论（序列化失败，请按 reason 判断）：\n" + subResults;
        }
    }

    /**
     * 调用单个子 Agent，返回结构化结果。
     * 超时/异常则降级为 Review(0.5)。
     *
     * @param agent 子 Agent
     * @param prompt Prompt
     * @param bizId 业务 ID
     * @return 结构化结果
     */
    private AuditAgentResult callAgent(ReactAgent agent, String prompt, String bizType, Long bizId) {
        try {
            // 1. 调用 Agent.call 获取文本输出
            String text = agent.call(
                    prompt,
                    RunnableConfig.builder().threadId("aiAudit_" + bizType + "_" + bizId + "_" + agent.name()).build()
            ).getText();

            // 2. 解析 JSON 输出为结构化对象
            // 使用 ==> 改用 LenientJsonExtractor 兜底 fence/前后文本，避免走"重试 1 次"消耗额外 LLM 调用
            AuditAgentResult result = LenientJsonExtractor.parse(text, AuditAgentResult.class, objectMapper);
            result.setAgentName(agent.name());
            // ⚠️ 2026-08-07 修复：Agent prompt 约定 suggestion 输出 Pass/Block/Review（首字母大写），
            // 与 AiAuditSuggestionEnum（小写 pass/review/block）不一致 → 统计页按小写匹配三个子 Agent 行全部落空。
            // 统一归一化为枚举小写值（未知值兜底 review——人工复核最安全）
            result.setSuggestion(normalizeSuggestion(result.getSuggestion()));

            // 3. 返回结果
            return result;
        } catch (Exception e) {
            // 审查修正：异常必须留痕（2026-08-07 事故：3 Agent 全失败但无任何日志，排查全靠 StTemplateRenderer 的 ERROR 行）
            log.warn("[aiAudit] Agent {} 调用失败: {}", agent.name(), e.getMessage(), e);
            AuditAgentResult fallback = new AuditAgentResult();
            fallback.setAgentName(agent.name());
            fallback.setSuggestion(AiAuditSuggestionEnum.REVIEW.getValue());
            fallback.setConfidence(0.5);
            fallback.setReason("Agent 调用失败: " + e.getMessage());
            fallback.setFailed(true);
            return fallback;
        }
    }

    /**
     * 构建 子Agent Prompt
     *
     * @param context 上下文
     * @return Prompt
     */
    private String buildPrompt(AuditContext context) {
        return String.format("请审核以下资源：图片/封面URL=%s，标题=%s，描述=%s，分类=%s，标签=%s",
                context.getResourceUrl(), context.getTitle(), context.getDescription(),
                context.getCategoryName(), context.getTags());
    }

    // 仅向内容安全 Agent 提供额外画面，语义和元数据 Agent 不需要批量签名链接。
    static String buildSafetyPrompt(AuditContext context, String prompt) {
        List<String> frames = context.getExtraFrameUrls();
        if (frames == null || frames.isEmpty()) return prompt;
        return prompt + "\n视频采样帧（已含封面），请调用 check_video_frames 一次检查以下全部地址：\n"
                + String.join("\n", frames);
    }

    /**
     * 归一化 Agent 输出的 suggestion 为枚举小写值（Pass/Block/Review → pass/block/review）
     *
     * <p>⚠️ 2026-08-07：子 Agent prompt 约定大写首字母输出，与 AiAuditSuggestionEnum 小写不一致，
     * 导致统计页/记录页按小写匹配落空。大小写不敏感匹配，未知值兜底 review（人工复核最安全）。
     */
    private String normalizeSuggestion(String suggestion) {
        if (StrUtil.isBlank(suggestion)) {
            return AiAuditSuggestionEnum.REVIEW.getValue();
        }
        for (AiAuditSuggestionEnum e : AiAuditSuggestionEnum.values()) {
            if (e.getValue().equalsIgnoreCase(suggestion)) {
                return e.getValue();
            }
        }
        log.warn("[aiAudit] 子 Agent 返回未知 suggestion 值，兜底 review: {}", suggestion);
        return AiAuditSuggestionEnum.REVIEW.getValue();
    }

}
