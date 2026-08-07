package com.yzh.aizhikuresourcebackend.service.workflow;

import com.yzh.aizhikuresourcebackend.ai.audit.MultiAgentAuditOrchestrator;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditContext;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.TranscodeStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditPhaseEnum;
import com.yzh.aizhikuresourcebackend.domain.event.VideoTranscodeCompletedEvent;
import com.yzh.aizhikuresourcebackend.mapper.VideoMapper;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.service.ContentViolationLogService;
import com.yzh.aizhikuresourcebackend.service.WorkflowService;
import com.yzh.aizhikuresourcebackend.service.review.AuditableResource;
import com.yzh.aizhikuresourcebackend.service.review.ReviewService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 审核 → 工作流桥接器
 * 在资源事务提交后异步判断是否需要创建工作流实例
 * 与 `fillReviewInfo` 解耦，避免在审核判定逻辑中耦合工作流创建。
 *
 * @author yzh
 * @since 2026/7/27
 */
@Component
@Slf4j
public class ReviewWorkflowBridge {

    // 新增配置开关与 AI 触发（保持旧行为不变）
    @Value("${aizhiku.ai.audit.enabled}")
    private boolean aiAuditEnabled;

    @Resource
    private WorkflowService workflowService;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private VideoMapper videoMapper;

    @Resource
    private MultiAgentAuditOrchestrator multiAgentAuditOrchestrator;

    @Resource
    @Lazy
    private ContentViolationLogService contentSafetyScanService;

    @Resource
    private FileAccessService fileAccessService;

    @Resource
    private ReviewService reviewService;

    private static final String WF_LOCK_PREFIX = "aiZhiKu:wf:create:";

    /**
     * 在资源上传/编辑事务提交后调用（不可在事务内直接调用）。
     * 判断：如果资源进入了待审状态（reviewStatus=REVIEWING），则按空间类型创建对应的工作流实例。
     *
     * @param resource       可审核资源（事务提交后的实体快照，此时 visibility 已变更为 SHARED）
     * @param applicantId    申请人 ID
     * @param prevVisibility 申请前的可见性，由调用方（ServiceImpl）在修改 visibility 之前捕获并传入。
     *                       - 编辑场景：传旧值（如 "private" / "team"），拒绝时精确还原
     *                       - 上传场景：资源新建，无历史状态，传 null 即可
     */
    public void bridgeAfterCommit(AuditableResource resource, Long applicantId, String prevVisibility) {
        if (!Objects.equals(resource.getReviewStatus(), ReviewStatusEnum.REVIEWING.getValue())) {
            return; // 自动通过，无需工作流
        }

        // 新增：AI 预审（异步，不阻塞工作流创建）
        // ⚠️ 决策 #16：VIDEO 跳过 —— 上传时转码未完成、无帧可审，AI 触发独占 onTranscodeCompleted（事件携带封面+关键帧 URL）
        if (aiAuditEnabled) {
            try {
                if (resource.getTargetType() == ResourceTypeEnum.VIDEO) {
                    // 编辑已转码视频：转码完成 → 直接触发（封面已落库，无需等事件）
                    Video v = videoMapper.selectById(resource.getTargetId());
                    if (v != null && Objects.equals(v.getTranscodeStatus(), TranscodeStatusEnum.COMPLETED.getValue())) {
                        triggerVideoAudit(v);
                    }
                    // processing/pending：转码事件稍后会触发，这里跳过，不会丢审核
                    // failed：无帧可审，跳过（正确行为）
                } else {
                    // 图片/文档：原逻辑不变
                    AuditContext ctx = buildAuditContext(resource);
                    multiAgentAuditOrchestrator.auditAsync(ctx.getBizType(), ctx.getBizId(), ctx);
                }
            } catch (Exception e) {
                // AI 预审失败绝不影响工作流创建（如 getResourceInfo 遇布隆过滤器未登记返回 null 等）
                log.warn("AI 预审触发失败，跳过（工作流创建不受影响）: type={}, id={}, err={}",
                        resource.getTargetType(), resource.getTargetId(), e.getMessage());
            }
        }
        // 以下原有逻辑保持不变（锁 → findPendingInstance → startAudit）

        String bizType = resource.getTargetType().getValue();
        Long bizId = resource.getTargetId();
        String lockKey = WF_LOCK_PREFIX + bizType + ":" + bizId;
        RLock lock = redissonClient.getLock(lockKey);

        try {
            // waitTime = 0 （不等锁），leaseTime = 10s （持锁上限，兜底防死锁）
            // 10s 的 原因是 startAudit 事务通常在 1s 内完成并提交，10s 够用
            if (!lock.tryLock(0, 10, TimeUnit.SECONDS)) {
                log.info("工作流创建锁被占用，跳过工作流创建: bizType={}, bizId={}", bizType, bizId);
                return;
            }
            // findPendingInstance 在锁内执行，与 startAudit 的 insert 之间 无并发关系
            // DB 唯一约束 uk_biz_pending 作为最终兜底的（见 startAudit 的 DuplicateKeyException 处理）
            Long existingId = workflowService.findPendingInstance(bizType, bizId);
            if (existingId != null) {
                log.info("资源已有进行中工作流，复用: bizType={}, bizId={}, instanceId={}", bizType, bizId, existingId);
                return;
            }
            // 创建工作流实例
            WorkflowInstance workflowInstance = workflowService.startAudit(bizType, bizId, applicantId, resource.getSpaceId(), prevVisibility);
            log.info("审核工作流已创建: bizType={}, bizId={}, instanceId={}", bizType, bizId, workflowInstance.getId());

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("工作流创建被中断: bizType={}, bizId={}", bizType, bizId);
        } catch (Exception e) {
            log.error("工作流创建异常: bizType={}, bizId={}", bizType, bizId, e);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 视频转码完成事件监听器
     * Layer 0：内容物化即 IMS 扫描一次，与审核状态无关（决策 C）——
     *          private 视频转码完成也会被扫，之后编辑成 shared 无需再扫（triggerVideoAudit 不含 Layer 0）
     * Layer 2：仅当视频处于待审状态时触发 AI 审核（AI 随审核入口触发；编辑已转码视频走 triggerVideoAudit）
     *
     * @param event 视频转码完成事件
     */
    @Async("aiAuditExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)  // 双重保障：事件本身也是 afterCommit 发的
    public void onTranscodeCompleted(VideoTranscodeCompletedEvent event) {
        if (!aiAuditEnabled) return;
        Video video = videoMapper.selectById(event.getVideoId());
        if (video == null) return;

        // Layer 2：AI 审核仅随审核入口触发（此处只审待审视频）
        if (Objects.equals(video.getReviewStatus(), ReviewStatusEnum.REVIEWING.getValue())) {
            AuditContext ctx = buildAuditContext(video);
            ctx.setResourceUrl(event.getCoverUrl());                // 主图 = 封面
            ctx.setExtraFrameUrls(event.getKeyFrameUrls());         // ContentSafetyAgent 逐帧检测
            multiAgentAuditOrchestrator.auditAsync(ResourceTypeEnum.VIDEO.getValue(), video.getId(), ctx);
        }

        // Layer 0：收集所有帧 URL（封面 + 关键帧），与审核状态无关
        // 封面截帧失败时 coverUrl/keyFrameUrls 可能含 null，过滤后再扫描
        // ⚠️ 2026-08-07 修复：纯 COS key 转公网访问 URL（公开→CDN 直链 / 私有→预签名 2h / 外部→直通），
        //    否则 IMS 云端无法下载图片（ResourceUnavailable.ImageDownloadError）
        boolean isPublic = reviewService.isResourcePublic(video);
        List<String> frameUrls = new ArrayList<>();
        if (event.getCoverUrl() != null) {
            frameUrls.add(fileAccessService.resolveAccessUrl(event.getCoverUrl(), isPublic));
        }
        if (event.getKeyFrameUrls() != null) {
            event.getKeyFrameUrls().stream().filter(Objects::nonNull)
                    .map(f -> fileAccessService.resolveAccessUrl(f, isPublic))
                    .forEach(frameUrls::add);
        }
        contentSafetyScanService.scanAsync(
                ResourceTypeEnum.VIDEO.getValue(),
                event.getVideoId(),
                frameUrls,
                "video_frame");
    }

    /**
     * 视频 AI 审核统一入口（仅 Layer 2 AI 预审，不含 Layer 0 IMS 扫描）
     * <p>
     * 适用：编辑已转码视频（transcodeStatus=completed，封面已落库 thumbnailUrl，无需等转码事件）。
     * 约定：
     * 1. 只审 reviewStatus=REVIEWING（与 onTranscodeCompleted 的 REVIEWING 门控一致）；
     * 2. 不做 IMS 扫描——转码完成时（onTranscodeCompleted）已扫过同一批帧，编辑不换文件，重复扫无意义；
     * 3. 关键帧目前只有封面（keyFrame 提取为 TODO 占位，见 FfmpegVideoProcessingStrategy），
     *    将来关键帧落库后改读 DB 字段即可。
     *
     * @param video 视频实体（已转码完成）
     */
    private void triggerVideoAudit(Video video) {
        if (!aiAuditEnabled) return;
        if (video == null || !Objects.equals(video.getReviewStatus(), ReviewStatusEnum.REVIEWING.getValue())) {
            return; // 只审待审视频
        }
        AuditContext ctx = buildAuditContext(video);
        ctx.setResourceUrl(video.getThumbnailUrl());   // 主图 = 封面（DB 已持久化）
        // 关键帧：目前仅封面（FfmpegVideoProcessingStrategy 中 keyFrame 提取是 TODO 占位）
        ctx.setExtraFrameUrls(video.getThumbnailUrl() == null ? List.of() : List.of(video.getThumbnailUrl()));
        multiAgentAuditOrchestrator.auditAsync(ResourceTypeEnum.VIDEO.getValue(), video.getId(), ctx);
    }

    /**
     * 构建 AI 审核上下文
     *
     * @param resource 可审核资源
     * @return 审核上下文
     */
    private AuditContext buildAuditContext(AuditableResource resource) {
        AuditContext auditContext = new AuditContext();
        auditContext.setBizType(resource.getTargetType().getValue());
        auditContext.setBizId(resource.getTargetId());
        auditContext.setSpaceId(resource.getSpaceId());
        auditContext.setUserId(resource.getUserId());
        auditContext.setAuditPhase(AiAuditPhaseEnum.SHARE_APPLY.getValue());
        ResourceInfo resourceInfo = workflowService.getResourceInfo(resource.getTargetType().getValue(), resource.getTargetId());
        auditContext.setResourceUrl(resourceInfo.getThumbnail());
        auditContext.setTitle(resourceInfo.getTitle());
        auditContext.setDescription(resourceInfo.getDescription());
        auditContext.setCategoryName(resourceInfo.getCategoryName());
        auditContext.setTags(resourceInfo.getTags());
        return auditContext;
    }
}