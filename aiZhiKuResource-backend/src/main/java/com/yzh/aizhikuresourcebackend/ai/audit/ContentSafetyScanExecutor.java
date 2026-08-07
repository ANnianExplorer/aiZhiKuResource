package com.yzh.aizhikuresourcebackend.ai.audit;

import cn.hutool.json.JSONUtil;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.yzh.aizhikuresourcebackend.constant.ContentSafetyConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.AuditResultPushDTO;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationLog;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.ContentViolationActionEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.ImsLabelEnum;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.mapper.ContentViolationLogMapper;
import com.yzh.aizhikuresourcebackend.service.WechatPushLogService;
import com.yzh.aizhikuresourcebackend.service.WorkflowService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 内容安全扫描执行器
 * (原scanAsync)根因：@Async + @CircuitBreaker 同一方法上，代理链外层 @Async 提交 void 任务后立即返回——IMS
 * 的异常发生在异步线程内，断路器看到的是"提交成功"，计数永不增长（只有线程池满走 CallerRunsPolicy 时才可能同步抛）。
 * 方案（推荐）：拆薄壳 + 独立 Bean 同步受保护方法
 *
 * @author yzh
 * @since 2026/8/6
 */
@Component
@Slf4j
public class ContentSafetyScanExecutor {

    @Resource
    private TencentImsClient tencentImsClient;

    @Resource
    private ContentViolationLogMapper violationLogMapper;

    @Resource
    private WechatPushLogService wechatPushService;

    @Resource
    private WorkflowService workflowService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ResourceRouter resourceRouter;

    /** IMS 总开关（唯一门控点：scanAsync 薄壳与补扫消费者都经此） */
    @Value("${aizhiku.ai.ims.enabled}")
    private Boolean imsEnabled;

    /**
     * IMS suggestion 严重度：Pass=0 < Review=1 < Block=2
     */
    public static int severity(String suggestion) {
        if (suggestion == null) return 0;
        if (ContentSafetyConstant.IMS_BLOCK.equalsIgnoreCase(suggestion)) return 2;
        if (ContentSafetyConstant.IMS_REVIEW.equalsIgnoreCase(suggestion)) return 1;
        return 0;
    }

    /**
     * 扫描并落库违规日志
     *
     * <p>异常策略（2026-08-07 变更）：不再配置 fallbackMethod——IMS 调用失败/熔断拒绝的异常直接上抛，
     * 由调用方决定是否入补扫队列（上传路径 scanAsync catch → enqueueRetry；补扫路径 RetryScheduler catch →
     * 计数重入）。入队只存 type:id:scanType（URL 现场重建，预签名不过期），见 {@link #enqueueRetry}。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param mediaUrls  违规媒体 URL
     * @param scanType   扫描类型
     */
    @CircuitBreaker(name = "ims")
    public void executeScan(String targetType, Long targetId, List<String> mediaUrls, String scanType) {
        if (imsEnabled == null || !imsEnabled) {
            log.debug("[Layer0] IMS 未启用，跳过扫描: {}#{}", targetType, targetId);
            return;
        }
        // 原 scanAsync 的 IMS 循环 + 严重度比较 + Block/Review 分流 + 落库（整体搬移，保持同步）
        // 1. 批量调用 IMS，收集所有命中结果
        TencentImsClient.ImsResult worst = null;
        List<String> collectedLabels = new ArrayList<>();
        try {
            for (String url : mediaUrls) {
                // 1.1 调用 IMS，.checkImage() 返回 IMS 结果（label/score/建议）
                TencentImsClient.ImsResult r = tencentImsClient.checkImage(url);
                String suggestion = r.getSuggestion();
                // 1.2 筛选出 Block / Review
                // 如果是 Pass，则跳过
                if (ContentSafetyConstant.IMS_PASS.equalsIgnoreCase(suggestion)) {
                    continue;
                }
                // 如果不是 Pass，则收集 label，并找出最严重的结果（Block > Review）
                if (r.getLabel() != null && !collectedLabels.contains(r.getLabel())) {
                    collectedLabels.add(r.getLabel());
                }
                // 1.3 找出最严重的结果
                if (worst == null || severity(suggestion) > severity(worst.getSuggestion())) {
                    worst = r;
                }

                // 1.4 命中 Block 提前中断
                if (ContentSafetyConstant.IMS_BLOCK.equalsIgnoreCase(suggestion)) {
                    break; // 命中 Block 立即中断，节约成本
                }
            }
        } catch (TencentCloudSDKException e) {
            // 抛给 @CircuitBreaker 感知（也可以直接 throw，让熔断器计数），此处包一层运行时异常
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "IMS 调用失败: " + e.getMessage());
        }

        // 2. 没有违规 则返回
        if (worst == null) {
            log.debug("[Layer0] pass: {}#{}", targetType, targetId);
            return;
        }

        // 命中 Block / Review → 落库违规日志
        String levelNormalized = ContentSafetyConstant.IMS_BLOCK.equalsIgnoreCase(worst.getSuggestion()) ? ContentSafetyConstant.LEVEL_BLOCK : ContentSafetyConstant.LEVEL_REVIEW;
        ContentViolationLog logRecord = new ContentViolationLog();
        logRecord.setTargetType(targetType);
        logRecord.setTargetId(targetId);

        // 获取资源所有者 ID 与所属空间（spaceId 用于管理端资源列跳转切私有空间 tab）
        ResourceInfo resourceInfo = resourceRouter.getResourceInfo(targetType, targetId);
        logRecord.setUserId(resourceInfo == null ? null : resourceInfo.getAuthorId());
        logRecord.setSpaceId(resourceInfo == null ? null : resourceInfo.getSpaceId());
        logRecord.setScanType(scanType);
        logRecord.setRiskLevel(levelNormalized);
        logRecord.setRiskLabels(JSONUtil.toJsonStr(collectedLabels));  // JSON 数组：["Porn"] / ["Ad", "Polity"]
        // ⚠️ 2026-08-07 扩表：子标签 + 置信度入库（管理端展示判定原因细节：如 WomenSexyLeg / 0.9）
        logRecord.setSubLabel(worst.getSubLabel());
        logRecord.setScore(worst.getScore());
        logRecord.setImsRequestId(worst.getRequestId());               // 需要 TencentImsClient.ImsResult 增加 requestId 字段并透传 resp.getRequestId()；
        logRecord.setHandledAt(new Date());

        if (ContentSafetyConstant.LEVEL_BLOCK.equals(levelNormalized)) {
            // ⚠️ 2026-08-07 处置语义变更（用户决策）：不再软删——资源保留并标记"审核不通过"
            // （reviewStatus=REJECT + reviewMessage=IMS 标签），管理端列表与空间属主可见违规内容；
            // 误判恢复由 restoreResource 反向回置 PASS（违规日志页"恢复"按钮）
            // ⚠️ reviewMessage 展示用中文（IMS 英文 label → ImsLabelEnum 翻译，未知标签原样返回）
            resourceRouter.rejectResource(targetType, targetId,
                    "内容安全审核未通过（IMS: " + String.join(", ", ImsLabelEnum.translateAll(collectedLabels)) + "）");
            logRecord.setHandledAction(ContentViolationActionEnum.REJECT_MARK.getValue());
            pushViolationNotification(targetType, targetId, collectedLabels, resourceInfo);
        } else {
            // ⚠️ 2026-08-07 review-queue 消费端落地（决策 B）：Review 级不再入队（Redis 队列冗余且可能丢失），
            // 仅落库（riskLevel=review, handledAction=notify_only, recheckStatus 默认 null=待复核），
            // 由 ContentViolationRecheckScheduler 定时扫描日志表触发 Layer 2 深度复核（查表比队列可靠）
            logRecord.setHandledAction(ContentViolationActionEnum.NOTIFY_ONLY.getValue());
        }
        violationLogMapper.insert(logRecord);
        log.info("[Layer0] {} 命中：{}#{}, labels={}, action={}",
                levelNormalized, targetType, targetId, collectedLabels, logRecord.getHandledAction());
    }


    /**
     * 入补扫队列（IMS 调用失败/熔断拒绝后的首次入队，由调用方 catch 后触发）
     *
     * <p>⚠️ 2026-08-07 payload 瘦身（预签名 URL 过期死循环修复）：只存 type:id:scanType，
     * <b>不存 URL 快照</b>——私有资源预签名 URL 仅 2h 有效，入队时生成的快照补扫时大概率已过期，
     * 导致 IMS 持续 ImageDownloadError 死循环。补扫时由 ContentSafetyRetryScheduler
     * 查实体 + resolveAccessUrl 现场重建新鲜 URL（永远不过期）。
     *
     * @param targetType 资源类型（picture / video）
     * @param targetId   资源 ID
     * @param scanType   扫描类型（image / video_cover / video_frame）
     */
    public void enqueueRetry(String targetType, Long targetId, String scanType) {
        String payload = targetType + ":" + targetId + ":" + scanType;
        stringRedisTemplate.opsForList().rightPush(ContentSafetyConstant.RETRY_QUEUE_KEY, payload);
    }

    /**
     * 发送违规通知（微信推送） -- > 基础是在资源上传之后异步审核 触发
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param labels     违规标签列表
     * @param info       资源信息
     */
    private void pushViolationNotification(String targetType, Long targetId, List<String> labels, ResourceInfo info) {

        if (info == null || info.getAuthorId() == null) {
            log.warn("[Layer0] 无法推送违规下架通知（资源属主缺失）: {}#{}, labels={}", targetType, targetId, labels);
            return;   // 属主都没有，推送没有意义
        }
        AuditResultPushDTO auditResultPushDTO = new AuditResultPushDTO();
        auditResultPushDTO.setReceiverUserId(info.getAuthorId());
        auditResultPushDTO.setResourceTitle(info.getTitle());
        auditResultPushDTO.setResourceType(targetType);
        auditResultPushDTO.setResourceId(targetId);
        auditResultPushDTO.setApproved(false);
        // ⚠️ 微信推送文案用中文（IMS 英文 label → ImsLabelEnum 翻译）
        auditResultPushDTO.setRejectReason(labels.isEmpty()
                ? "上传的资源内容违规"
                : String.join(", ", ImsLabelEnum.translateAll(labels)));

        WorkflowInstance instance = workflowService.findPendingInstanceObject(targetType, targetId);
        if (instance != null) {
            auditResultPushDTO.setWorkflowInstanceId(instance.getId());
        }
        wechatPushService.pushAuditResult(auditResultPushDTO);
        log.info("[Layer0] 违规下架推送完成: {}#{}, labels={}", targetType, targetId, labels);
    }
}