package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagSetRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagsQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.video.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Category;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.domain.enums.*;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagVO;
import com.yzh.aizhikuresourcebackend.domain.vo.video.UploadVideoResult;
import com.yzh.aizhikuresourcebackend.domain.vo.video.VideoVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.ResourceExistenceBloomFilter;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.StpKit;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmission;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmissionRequest;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadQuotaService;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadRequestIds;
import com.yzh.aizhikuresourcebackend.manager.upload.video.VideoProcessingStrategy;
import com.yzh.aizhikuresourcebackend.manager.upload.video.VideoUploadTemplate;
import com.yzh.aizhikuresourcebackend.mapper.ResourceSpaceApplyMapper;
import com.yzh.aizhikuresourcebackend.mapper.VideoMapper;
import com.yzh.aizhikuresourcebackend.service.*;
import com.yzh.aizhikuresourcebackend.service.review.ReviewService;
import com.yzh.aizhikuresourcebackend.service.workflow.ReviewWorkflowBridge;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【video(视频资源表)】的数据库操作Service实现
 * @createDate 2026-07-07 17:46:17
 */
@Service
@Slf4j
public class VideoServiceImpl extends ServiceImpl<VideoMapper, Video> implements VideoService {

    // 秒传去重锁的 key 前缀
    private static final String CAS_LOCK_PREFIX = "aiZhiKu:video:cas:lock:";
    // 文件大小限制 500 MB
    private static final long MAX_FILE_SIZE = 500 * 1024 * 1024;

    // 🔀 策略模式：Spring 按 video.mode 自动注入对应实现，不导入任何具体策略类
    @Resource
    private VideoProcessingStrategy videoStrategy;
    @Resource
    private TransactionTemplate transactionTemplate;
    @Resource
    private CosManager cosManager;
    @Resource
    private FileAccessService fileAccessService;
    @Resource
    private UploadQuotaService uploadQuotaService;
    @Resource
    private ResourceTagService resourceTagService;
    @Resource
    private SpaceService spaceService;
    @Resource
    private UserService userService;
    @Resource
    private CategoryServiceImpl categoryService;
    @Resource
    private RedissonClient redissonClient;
    @Resource
    private VideoUploadTemplate videoUploadTemplate;
    @Resource
    private ReviewService reviewService;
    @Resource
    @Lazy
    private ReviewWorkflowBridge reviewWorkflowBridge;
    @Lazy
    @Resource
    private WorkflowService workflowService;
    @Resource
    private CommonCacheManager commonCacheManager;
    @Resource
    private ResourceSpaceApplyMapper resourceSpaceApplyMapper;
    @Resource
    private ResourceExistenceBloomFilter resourceExistenceBloomFilter;
    // ── 配置 ──
    @Value("${video.upload.max-size:524288000}")  // 默认 500MB
    private long maxUploadSize;

    // ═══════════════════════════════════════════════════════════
    // 上传（公共逻辑 + 策略差异点）
    // 差异：afterCommit 触发转码，而非仅删旧文件
    // ═══════════════════════════════════════════════════════════
    @Value("${video.mode:ffmpeg}")  // 默认 FFmpeg 模式
    private String videoMode;

    /**
     * 上传视频
     *
     * @param file   视频文件
     * @param req    上传参数
     * @param userId 用户 ID
     * @return 视频信息
     */
    @Override
    public VideoVO uploadVideo(MultipartFile file, VideoUploadRequest req, Long userId,
                               UploadAdmission admission) {
        final UploadAdmission quota = admission == null ? UploadAdmission.noop() : admission;
        try {
            if (quota.isAlreadyCompleted()) {
                // 同一请求 ID 已成功落库：直接返回原视频，绝不再次写 COS
                Video existing = this.getById(quota.getExistingResourceId());
                ThrowUtils.throwIf(existing == null, ErrorCode.NOT_FOUND_ERROR, "原上传请求对应的视频不存在");
                return getVideoVO(existing, userId);
            }
            return doUploadVideo(file, req, userId, quota);
        } catch (RuntimeException e) {
            uploadQuotaService.release(quota, "video upload failed: " + e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * 视频上传主流程：额度凭证的确认/释放由 {@link #uploadVideo} 统一收口。
     */
    private VideoVO doUploadVideo(MultipartFile file, VideoUploadRequest req, Long userId,
                                  UploadAdmission quota) {
        // 1. 参数与空间容量预检（无事务，对齐 DocumentServiceImpl.preCheckUpload）
        Long spaceId = req.getSpaceId();
        preCheckUpload(file, spaceId, userId);

        // 2. 判断是否是首次上传，根据数据库
        Long videoId = null;
        if (req.getId() != null) {
            videoId = req.getId();
        }
        Video oldVideo = null;

        // 提取 key，后续传进 doPersistUpload
        String oldCosKey = null;
        Long oldFileSize = 0L;
        if (videoId != null) {
            oldVideo = this.getById(videoId);
            ThrowUtils.throwIf(oldVideo == null, ErrorCode.NOT_FOUND_ERROR);
            ThrowUtils.throwIf(ObjUtil.notEqual(oldVideo.getSpaceId(), spaceId),
                    ErrorCode.OPERATION_ERROR, "空间不一致");
            oldCosKey = oldVideo.getUrl(); // url 存的是 COS key
            oldFileSize = oldVideo.getFileSize();
        }

        // 3. 上传视频到 cos，事务外
        String pathPrefix = buildPathPrefix(userId, spaceId);

        UploadVideoResult uploadResult;
        try {
            uploadResult = uploadQuotaService.uploadObject(quota, pathPrefix,
                    prefix -> videoUploadTemplate.uploadVideo(file, prefix));
        } catch (com.yzh.aizhikuresourcebackend.exception.UploadAdmissionException e) {
            throw e;
        } catch (Exception e) {
            log.error("视频 COS 上传失败: userId={}", userId, e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "上传视频失败");
        }
        // 4. MD5 秒传去重 + 数据库持久化（事务内）
        String fileMd5 = uploadResult.getFileMd5();
        RLock lock = redissonClient.getLock(CAS_LOCK_PREFIX + fileMd5);
        Video persisted;
        try {
            // lock.lock(3, TimeUnit.SECONDS); // 锁 3 秒
            /**
             不传 leaseTime → 触发 Redisson 看门狗机制：每 10s（默认 lockWatchdogTimeout/3）自动续期一次，
             只要持锁线程还活着（没有崩溃/长时间阻塞），锁就不会因为业务耗时较长而提前释放；
             即便进程真的崩溃，看门狗线程也会随之停止，锁最终仍会在 lockWatchdogTimeout（默认 30s）后自动释放，不会死锁
             **/
            lock.lock();
            // 5. 判断是否有 重复文件
            Video existing = this.getOne(new LambdaQueryWrapper<Video>()
                    .eq(Video::getFileMd5, fileMd5)
                    .eq(Video::getUserId, userId)
                    .eq(spaceId != null, Video::getSpaceId, spaceId)    // 有空间 → 同空间去重
                    .isNull(spaceId == null, Video::getSpaceId)           // 公共库 → IS NULL 去重
                    .last("LIMIT 1"));
            if (existing != null) {
                // 用户已经有了 该文件，直接复用相关的文件Url，删除新上传的 重复的 video 文件；
                // 本次未产生新资源，退还预占额度
                cosManager.deleteObjectAsync(uploadResult.getCosKey());
                uploadQuotaService.release(quota, "duplicate file reuse");
                return getVideoVO(existing, userId);
            }
            if (oldVideo != null) {
                oldFileSize = oldVideo.getFileSize();
            }

            // 6. 事务内控制完成视频保持和空间信息更新（要判断是否有空间）
            // DB 落库 + 容量更新 + 标签等关联
            persisted = doPersistUpload(req, userId, uploadResult, videoId, oldFileSize, spaceId, oldCosKey, quota);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }

        // 7. 事务外副作用：发事件（触发 AI 审核、工作流、Elasticsearch 索引 等）
        // todo 发送事件，需要自定义 DocumentUploadedEvent 类，需自行定义（extends ApplicationEvent 或普通 POJO 均可）
        // applicationEventPublisher.publishEvent(new DocumentUploadedEvent(persisted));
        return getVideoVO(persisted, userId);
    }

    /**
     * 持久化上传结果
     *
     * @param result      上传结果
     * @param oldCosKey   旧视频的 COS Key
     * @param oldFileSize 旧视频的文件大小
     * @param req         上传参数
     * @param userId      用户 ID
     * @param spaceId     空间 ID
     * @return 持久化后的视频
     */
    private Video doPersistUpload(VideoUploadRequest req, Long userId,
                                  UploadVideoResult result, Long videoId, Long oldFileSize, Long spaceId,
                                  String oldCosKey, UploadAdmission quota) {
        return transactionTemplate.execute(status -> {
            try {
                Video video = new Video();
                video.setUserId(userId);
                video.setSpaceId(spaceId);
                video.setTitle(req.getTitle());
                video.setUrl(result.getUrl());
                video.setFileSize(result.getFileSize());
                video.setFileFormat(result.getFileFormat());
                if (result.getMetadata() != null) {
                    video.setDuration(result.getMetadata().getDuration());
                    video.setWidth(result.getMetadata().getWidth());
                    video.setHeight(result.getMetadata().getHeight());
                    video.setBitrate(result.getMetadata().getBitrate());
                    video.setFileMd5(result.getMetadata().getFileMd5());
                }
                // 设置可见性：上传请求中的 visibility 优先，否则按空间类型取默认值
                if (StrUtil.isNotBlank(req.getVisibility())) {
                    String vis = req.getVisibility();
                    ThrowUtils.throwIf(!ResourceVisibilityEnum.getValues().contains(vis),
                            ErrorCode.PARAMS_ERROR, "visibility 非法值");
                    reviewService.validateVisibility(vis, req.getSpaceId());
                    video.setVisibility(vis);
                } else {
                    video.setVisibility(reviewService.resolveDefaultVisibility(req.getSpaceId()));
                }
                video.setTranscodeStatus(TranscodeStatusEnum.PENDING.getValue());
                video.setTranscodeMode(videoMode);
                User loginUser = userService.getById(userId);
                reviewService.fillReviewInfo(video, loginUser);

                // 如果是更新
                if (videoId != null) {
                    // 加入更多字段
                    video.setId(videoId);
                    video.setEditTime(new Date());

                    // 事务提交之后才删除旧的 COS 文件，保证 DB 回滚时文件不会丢
                    if (StrUtil.isNotBlank(oldCosKey)) {
                        final String keyToDelete = oldCosKey;
                        TransactionSynchronizationManager.registerSynchronization(
                                new TransactionSynchronization() {
                                    @Override
                                    public void afterCommit() {
                                        cosManager.deleteObjectAsync(keyToDelete);
                                    }
                                }
                        );
                    }
                }
                boolean b = this.saveOrUpdate(video);
                ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "保存视频失败");
                // 与资源落库同一事务：结算实际字节
                uploadQuotaService.confirm(quota, video.getFileSize() == null ? 0L : video.getFileSize(),
                        video.getId());
                if (spaceId != null) {
//                    boolean update = spaceService.lambdaUpdate()
//                            .eq(Space::getId, spaceId)
//                            .setSql("totalSize = totalSize + " + video.getFileSize() + " - " + oldFileSize)
//                            .setSql("totalCount = totalCount + " + (videoId != null ? 1 : 0))
//                            .update();
                    long deltaBytes = video.getFileSize() - oldFileSize;
                    int deltaCount = videoId == null ? 1 : 0;

                    // 关键改动：容量校验 + 累加更新合并为一条原子 SQL，
                    // WHERE totalSize + delta <= maxSize 保证并发上传时不会突破容量上限
                    boolean spaceUpdated = spaceService.updateSpaceUsedSize(spaceId, deltaBytes, deltaCount);
                    // 事务内抛异常自动回滚文档落库，事务外由上层 catch 触发 COS 对象清理
                    ThrowUtils.throwIf(!spaceUpdated, ErrorCode.OPERATION_ERROR, "空间容量不足，上传失败");
                }
                // 🔀 差异点：事务提交后异步触发转码（对齐 afterCommit 模式）
                TransactionSynchronizationManager.registerSynchronization(
                        new TransactionSynchronization() {
                            @Override
                            public void afterCommit() {
                                // 审核通过资源路由读取信息，派发转码前先登记资源并失效旧缓存。
                                commonCacheManager.invalidate(
                                        CommonCacheManager.CACHE_RESOURCE_INFO,
                                        ResourceTypeEnum.VIDEO.getValue() + ":" + video.getId(),
                                        CommonCacheManager.CacheLevel.BOTH
                                );
                                resourceExistenceBloomFilter.register(ResourceTypeEnum.VIDEO.getValue(), video.getId());
                                videoStrategy.triggerTranscode(video);
                            }
                        });

                // ② 事务提交之后再触发工作流创建判断（内部会检查 reviewStatus 是否为 REVIEWING，非 REVIEWING 直接 no-op）
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        reviewWorkflowBridge.bridgeAfterCommit(video, userId, null);
                    }
                });
                return video;
            } catch (Exception e) {
                log.error("视频持久化失败: userId={}, cosKey={}", userId, result.getCosKey(), e);
                status.setRollbackOnly();
                cosManager.deleteObjectAsync(result.getCosKey()); // 补偿清理
                if (e instanceof BusinessException) throw (BusinessException) e;
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "保存视频失败");
            }
        });
    }

    /**
     * 获取视频信息 VO
     *
     * @param video    视频
     * @param viewerId 访问者 ID
     * @return 视频信息
     */
    @Override
    public VideoVO getVideoVO(Video video, Long viewerId) {
        ThrowUtils.throwIf(video == null, ErrorCode.NOT_FOUND_ERROR, "视频不存在");
        boolean isPublic = reviewService.isResourcePublic(video);
        return buildVO(video, isPublic, viewerId, null, null, null);
    }

    /**
     * 删除视频
     *
     * @param id     视频 ID
     * @param userId 用户 ID
     */
    @Override
    public void deleteVideo(Long id, Long userId) {
        Video oldVideo = this.getById(id);
        ThrowUtils.throwIf(oldVideo == null, ErrorCode.NOT_FOUND_ERROR, "视频不存在");
        // 权限校验已由 Sa-Token 注解拦截

        transactionTemplate.execute(status -> {
            boolean result = this.removeById(id);
            ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "删除视频失败");
            if (oldVideo.getSpaceId() != null) {
                boolean update = spaceService.lambdaUpdate()
                        .eq(Space::getId, oldVideo.getSpaceId())
                        .setSql("totalSize = totalSize - " + oldVideo.getFileSize())
                        .setSql("totalCount = totalCount - 1")
                        .update();
                ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新空间信息失败");
            }

            // afterCommit：🔀 差异点 — 策略异步删媒体（FFmpeg/CI → COS 文件，VOD → DeleteMedia API）
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            videoStrategy.deleteMediaAsync(oldVideo);
                        }
                    });
            return true;
        });

        // 新增：失效资源信息缓存（资源已删除，避免后续命中脏缓存）
        commonCacheManager.invalidate(
                CommonCacheManager.CACHE_RESOURCE_INFO,
                ResourceTypeEnum.VIDEO.getValue() + ":" + id,
                CommonCacheManager.CacheLevel.BOTH
        );
        // 资源已物理删除，联动取消其可能存在的在途审核工作流，避免审核队列出现"僵尸审核"
        // 详见 Z-plan/D-upgrade/audit 审查报告 §2.4
        workflowService.cancelPendingWorkflow(ResourceTypeEnum.VIDEO.getValue(), id, "资源已删除");
    }

    /**
     * 编辑视频
     *
     * @param req    编辑请求
     * @param userId 用户 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void editVideo(VideoEditRequest req, Long userId, String clientIp) {
        ThrowUtils.throwIf(req == null, ErrorCode.PARAMS_ERROR, "参数为空");
        Long id = req.getId();
        String title = req.getTitle();
        String description = req.getDescription();
        Long categoryId = req.getCategoryId();
        List<String> tags = req.getTags();
        String visibility = req.getVisibility();
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMS_ERROR, "视频id不能为空");
        Video video = this.getById(id);
        ThrowUtils.throwIf(video == null, ErrorCode.NOT_FOUND_ERROR, "视频不存在");

        // ① 必须在修改 visibility 之前捕获旧值
        final String prevVisibility = video.getVisibility();

        ThrowUtils.throwIf(!Objects.equals(video.getUserId(), userId),
                ErrorCode.NO_AUTH_ERROR, "无权限");

        // null-guard 赋值（对齐 DocumentServiceImpl）
        if (StrUtil.isNotBlank(title)) video.setTitle(title);
        if (description != null) video.setDescription(description);
        if (categoryId != null) video.setCategoryId(categoryId);
        video.setEditTime(new Date());

        // 可见性校验（对齐 DocumentServiceImpl.validateDocumentVisibility）
        if (StrUtil.isNotBlank(visibility)) {
            ThrowUtils.throwIf(!ResourceVisibilityEnum.getValues().contains(visibility),
                    ErrorCode.PARAMS_ERROR, "visibility 非法值");
            reviewService.validateVisibility(visibility, video.getSpaceId());
            video.setVisibility(visibility);
        }

        // 编辑转公开：只占全站公开申请额度，不消耗个人日上传份数
        final UploadAdmission quota;
        boolean enteringShared = StrUtil.isNotBlank(visibility)
                && ResourceVisibilityEnum.SHARED.getValue().equals(visibility)
                && !ResourceVisibilityEnum.SHARED.getValue().equals(prevVisibility);
        if (enteringShared) {
            quota = uploadQuotaService.begin(UploadAdmissionRequest.builder()
                    .userId(userId)
                    .admin(userService.isAdmin(userService.getById(userId)))
                    .requestId(UploadRequestIds.serverGenerated())
                    .resourceType(ResourceTypeEnum.VIDEO.getValue())
                    .operation(UploadOperationEnum.EDIT_TO_SHARED)
                    .targetId(id)
                    .spaceId(video.getSpaceId())
                    .fingerprintSource("video:" + id + ":" + visibility)
                    .sharedSubmission(true)
                    .clientIp(clientIp)
                    .build());
        } else {
            quota = UploadAdmission.noop();
        }

        try {
            // 更新标签（对齐 DocumentServiceImpl）
            if (tags != null) {
                ResourceTagSetRequest tagReq = new ResourceTagSetRequest();
                tagReq.setTargetType(ResourceTypeEnum.VIDEO.getValue());
                tagReq.setTargetId(id);
                tagReq.setTags(tags);
                resourceTagService.setResourceTags(tagReq, userId);
                video.setTags(JSONUtil.toJsonStr(tags));
            }

            // 审核信息（编辑场景：传 prevVisibility 避免已审核通过的资源被重新打回 REVIEWING）
            reviewService.fillReviewInfo(video, userService.getById(userId), prevVisibility);
            transactionTemplate.execute(status -> {
                boolean ok = this.updateById(video);
                ThrowUtils.throwIf(!ok, ErrorCode.OPERATION_ERROR, "编辑视频失败");
                // 与编辑落库同一事务：转公开申请额度恰好结算一次
                uploadQuotaService.confirm(quota, 0L, id);
                return true;
            });

            // ② 事务提交之后再触发工作流创建判断（内部会检查 reviewStatus 是否为 REVIEWING，非 REVIEWING 直接 no-op）
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    reviewWorkflowBridge.bridgeAfterCommit(video, userId, prevVisibility);
                }
            });
            // 新增：失效资源信息缓存
            commonCacheManager.invalidate(
                    CommonCacheManager.CACHE_RESOURCE_INFO,
                    ResourceTypeEnum.VIDEO.getValue() + ":" + video.getId(),
                    CommonCacheManager.CacheLevel.BOTH
            );
        } catch (RuntimeException e) {
            uploadQuotaService.release(quota, "video edit-to-shared failed: " + e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * 更新视频
     *
     * @param videoUpdateRequest 视频更新请求
     * @param adminId            用户 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateVideo(VideoUpdateRequest videoUpdateRequest, Long adminId) {
        ThrowUtils.throwIf(videoUpdateRequest == null, ErrorCode.PARAMS_ERROR, "参数为空");
        Long id = videoUpdateRequest.getId();
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMS_ERROR, "视频id不能为空");
        Video oldVideo = this.getById(id);
        ThrowUtils.throwIf(oldVideo == null, ErrorCode.NOT_FOUND_ERROR, "视频不存在");

        // ① 必须在修改 visibility 之前捕获旧值
        final String prevVisibility = oldVideo.getVisibility();

        // 保存修改前的标签值用于后续比较（getTags() 返回 Object 类型，存的是 JSON 字符串）
        String oldTagsStr = oldVideo.getTags() != null ? oldVideo.getTags().toString() : null;
        if (StrUtil.isNotBlank(videoUpdateRequest.getTitle())) oldVideo.setTitle(videoUpdateRequest.getTitle());
        if (StrUtil.isNotBlank(videoUpdateRequest.getDescription()))
            oldVideo.setDescription(videoUpdateRequest.getDescription());
        if (videoUpdateRequest.getCategoryId() != null) oldVideo.setCategoryId(videoUpdateRequest.getCategoryId());
        List<String> tags = videoUpdateRequest.getTags();
        // 更新标签
        if (tags != null) {
            ResourceTagSetRequest resourceTagSetRequest = new ResourceTagSetRequest();
            resourceTagSetRequest.setTargetType(ResourceTypeEnum.VIDEO.getValue());
            resourceTagSetRequest.setTargetId(videoUpdateRequest.getId());
            resourceTagSetRequest.setTags(tags);
            resourceTagService.setResourceTags(
                    resourceTagSetRequest,
                    adminId
            );
            oldVideo.setTags(JSONUtil.toJsonStr(tags));
        }
        oldVideo.setEditTime(new Date());

        // 使用ReviewService添加审核信息（编辑场景：传 prevVisibility 避免已审核通过的资源被重新打回 REVIEWING）
        reviewService.fillReviewInfo(oldVideo, userService.getById(adminId), prevVisibility);

        // 如果tags更新了，审核信息加上管理员修改了tags
        if (tags != null && !JSONUtil.toJsonStr(tags).equals(oldTagsStr)) {
            oldVideo.setReviewMessage(oldVideo.getReviewMessage() + "\n 同时管理员修改了标签");
        }

        transactionTemplate.execute(status -> {
            boolean ok = this.updateById(oldVideo);
            ThrowUtils.throwIf(!ok, ErrorCode.OPERATION_ERROR, "编辑视频失败");
            return true;
        });

        // ② 事务提交之后再触发工作流创建判断（内部会检查 reviewStatus 是否为 REVIEWING，非 REVIEWING 直接 no-op）
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                reviewWorkflowBridge.bridgeAfterCommit(oldVideo, adminId, prevVisibility);
            }
        });

        // 新增：失效资源信息缓存
        commonCacheManager.invalidate(
                CommonCacheManager.CACHE_RESOURCE_INFO,
                ResourceTypeEnum.VIDEO.getValue() + ":" + oldVideo.getId(),
                CommonCacheManager.CacheLevel.LOCAL
        );
    }

    /**
     * 判断视频是否公开  -- 单独给controller用，其他模块请使用reviewService.isResourcePublic，避免循环依赖
     *
     * @param video 视频
     * @return 是否公开
     */
    @Override
    public boolean isVideoPublic(Video video) {
        return reviewService.isResourcePublic(video);
    }

    /**
     * 获取公开视频信息
     *
     * @param request 查询请求
     * @return 视频信息
     */
    @Override
    public Page<VideoVO> listPublicVideoVoByPage(VideoQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "参数为空");
        // 构建分页对象
        int current = request.getCurrent();
        int size = request.getPageSize();

        // 限制爬虫
        ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR, "禁止非法采集信息");

        // 空间权限与公开可见范围
        Long spaceId = request.getSpaceId();
        boolean hasSpaceView = spaceId != null
                && StpKit.SPACE.hasPermission(SpaceUserPermissionConstant.RESOURCE_VIEW);

        if (spaceId == null) {
            // 首页/公共广场：公共库 + 各空间已共享且审核通过的视频（不设 bePublic，避免排除空间内共享视频）
            request.setReviewStatus(ReviewStatusEnum.PASS.getValue());
            request.setVisibility(ResourceVisibilityEnum.SHARED.getValue());
        } else if (!hasSpaceView) {
            // 匿名或无空间权限：仅可看该空间内已共享且审核通过的视频
            request.setReviewStatus(ReviewStatusEnum.PASS.getValue());
            request.setVisibility(ResourceVisibilityEnum.SHARED.getValue());
        }
        // else：空间成员，保留请求原条件，可查看空间内全部视频

        // 空间成员：临时清空 spaceId，避免 getQueryWrapper 加无条件 WHERE spaceId = X 导致 OR 共享资源被滤掉
        if (spaceId != null && hasSpaceView) {
            request.setSpaceId(null);
        }
        QueryWrapper<Video> queryWrapper = getQueryWrapper(request);
        if (spaceId != null && hasSpaceView) {
            List<Long> sharedInIds = resourceSpaceApplyMapper.selectSharedBizIds(
                    ResourceTypeEnum.VIDEO.getValue(), spaceId, WorkFlowActionTypeEnum.APPROVE.getValue());
            if (!sharedInIds.isEmpty()) {
                queryWrapper.and(w -> w
                        .eq("spaceId", spaceId)
                        .or().in("id", sharedInIds));
            } else {
                queryWrapper.eq("spaceId", spaceId);
            }
        }
        Page<Video> page = this.page(new Page<>(current, size), queryWrapper);
        return this.getVideoVOPage(page, request);
    }

    /**
     * 获取视频列表（VO）
     *
     * @param request 搜索参数
     * @return 分页结果
     */
    private Page<VideoVO> getVideoVOPage(Page<Video> page, VideoQueryRequest request) {
        Page<VideoVO> pageVO = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());

        List<Video> videoList = page.getRecords();
        if (CollUtil.isEmpty(videoList)) {
            return pageVO;
        }

        // 批量查用户
        Set<Long> userIdSet = videoList.stream()
                .map(Video::getUserId)
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toSet());
        Map<Long, User> userMap = userService.listByIds(userIdSet)
                .stream()
                .collect(Collectors.toMap(User::getId, user -> user, (a, b) -> a));

        // 批量查标签（一次 IN 查询，解决 N+1）
        List<Long> videoIds = videoList.stream()
                .map(Video::getId)
                .collect(Collectors.toList());
        Map<Long, List<TagVO>> tagMap = resourceTagService.getResourceTagsBatch(
                ResourceTypeEnum.VIDEO.getValue(), videoIds);

        // 批量查分类（一次 listByIds，解决 N+1）
        Set<Long> categoryIds = videoList.stream()
                .map(Video::getCategoryId)
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toSet());
        Map<Long, Category> categoryMap = CollUtil.isEmpty(categoryIds) ? Collections.emptyMap()
                : categoryService.listByIds(categoryIds)
                .stream()
                .collect(Collectors.toMap(
                        Category::getId,  // `getId` 作为 key
                        category -> category,  // `category` 作为 value
                        (a, b) -> a) // 重复的分类 ID 只取第一个
                );
        Long viewerId = request.getUserId();
        List<VideoVO> videoVOList = videoList.stream()
                .map(video -> buildVO(
                        video,
                        reviewService.isResourcePublic(video),
                        viewerId,
                        userMap.get(video.getUserId()),
                        tagMap.get(video.getId()),
                        categoryMap.get(video.getCategoryId())
                ))
                .toList();

        pageVO.setRecords(videoVOList);
        return pageVO;
    }

    /**
     * 获取视频列表
     *
     * @param request 查询请求
     * @return 视频列表
     */
    @Override
    public Page<Video> listVideoByPage(VideoQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "参数为空");
        int current = request.getCurrent();
        int size = request.getPageSize();
        QueryWrapper<Video> queryWrapper = this.getQueryWrapper(request);
        return this.page(new Page<>(current, size), queryWrapper);
    }

    /**
     * 构建查询条件
     */
    private QueryWrapper<Video> getQueryWrapper(VideoQueryRequest videoQueryRequest) {
        QueryWrapper<Video> queryWrapper = new QueryWrapper<>();
        if (videoQueryRequest == null) {
            return queryWrapper;
        }
        Long id = videoQueryRequest.getId();
        String title = videoQueryRequest.getTitle();
        String searchText = videoQueryRequest.getSearchText();
        String fileFormat = videoQueryRequest.getFileFormat();
        Long categoryId = videoQueryRequest.getCategoryId();
        List<String> tags = videoQueryRequest.getTags();
        Integer reviewStatus = videoQueryRequest.getReviewStatus();
        Long spaceId = videoQueryRequest.getSpaceId();
        Long userId = videoQueryRequest.getUserId();
        String transcodeStatus = videoQueryRequest.getTranscodeStatus();
        String transcodeMode = videoQueryRequest.getTranscodeMode();
        Date startTime = videoQueryRequest.getStartTime();
        Date endTime = videoQueryRequest.getEndTime();
        String sortField = videoQueryRequest.getSortField();
        String sortOrder = videoQueryRequest.getSortOrder();

        // 所属判断
        boolean isPublic = videoQueryRequest.isBePublic();
        boolean isSpace = videoQueryRequest.isBeSpace();
        String visibility = videoQueryRequest.getVisibility();
        queryWrapper.eq(StrUtil.isNotBlank(visibility), "visibility", visibility);
        queryWrapper.isNull(isPublic, "spaceId");// 如果是公共，则spaceId为null
        // ⚠️ 2026-08-07 修复：原 reviewerName IS NULL 已注释，但空间 tab（beSpace 且无 spaceId）此前无任何空间限定
        // → 会连公共资源一起查。与 Picture 统一：空间语义 = spaceId 非空
        queryWrapper.isNotNull(isSpace, "spaceId");// 空间资源：spaceId 非空

        // 创建查询条件
        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjectUtil.isNotEmpty(userId), "userId", userId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(spaceId), "spaceId", spaceId);
        queryWrapper.eq(StrUtil.isNotBlank(fileFormat), "fileFormat", fileFormat);
        queryWrapper.like(StrUtil.isNotBlank(title), "title", title);
        queryWrapper.eq(ObjectUtil.isNotEmpty(reviewStatus), "reviewStatus", reviewStatus);
        queryWrapper.eq(ObjectUtil.isNotEmpty(categoryId), "categoryId", categoryId);
        queryWrapper.eq(StrUtil.isNotBlank(transcodeStatus), "transcodeStatus", transcodeStatus);
        queryWrapper.eq(StrUtil.isNotBlank(transcodeMode), "transcodeMode", transcodeMode);
        queryWrapper.ge(ObjUtil.isNotEmpty(startTime), "editTime", startTime);
        queryWrapper.lt(ObjUtil.isNotEmpty(endTime), "editTime", endTime);
        // 模糊查询
        if (StrUtil.isNotBlank(searchText)) {
            queryWrapper.and(wrapper -> wrapper.like("title", searchText)
                    .or().like("description", searchText));
        }
        // 标签
        if (CollUtil.isNotEmpty(tags)) {
            tags.forEach(tag -> {
                queryWrapper.like(StrUtil.isNotBlank(tag), "tags", "\"" + tag + "\"");
            });
        }
        // 排序
        // 动态排序（借鉴 Category 的排序模式）
        if (StrUtil.isNotBlank(sortField)) {
            ThrowUtils.throwIf(
                    !SortFieldsConstant.RESOURCE_ALLOWED_SORT_FIELDS.contains(sortField),
                    ErrorCode.PARAMS_ERROR, "非法排序字段"
            );
            queryWrapper.orderBy(StrUtil.isNotBlank(sortField), "ascend".equals(sortOrder), sortField);
        }
        return queryWrapper;
    }

    // ═══════════════════════════════════════════════════════════
    // 公共辅助方法（与策略无关）
    // ═══════════════════════════════════════════════════════════

    /**
     * 视频审核
     *
     * @param request 审核请求
     * @param adminId 管理员 ID
     */
    @Override
    public void doVideoReview(VideoReviewRequest request, Long adminId) {
        User loginUser = userService.getById(adminId);
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");

        Long videoId = request.getId();
        Integer reviewStatus = request.getReviewStatus();
        ReviewStatusEnum reviewStatusEnum = ReviewStatusEnum.getEnumByValue(reviewStatus);
        ThrowUtils.throwIf(videoId == null || ReviewStatusEnum.REVIEWING.equals(reviewStatusEnum),
                ErrorCode.PARAMS_ERROR, "参数错误");

        Video oldVideo = this.getById(videoId);
        ThrowUtils.throwIf(oldVideo == null, ErrorCode.NOT_FOUND_ERROR, "视频不存在");
        if (reviewStatus.equals(oldVideo.getReviewStatus())) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "请勿重复审核");
        }

        Video video = new Video();
        BeanUtils.copyProperties(request, video);
        video.setReviewerId(loginUser.getId());
        video.setReviewTime(new Date());
        boolean review = this.updateById(video);
        ThrowUtils.throwIf(!review, ErrorCode.OPERATION_ERROR, "视频审核失败");
    }

    /**
     * 预检上传
     *
     * @param file    文件
     * @param spaceId 空间 ID
     * @param userId  用户 ID
     */
    private void preCheckUpload(MultipartFile file, Long spaceId, Long userId) {
        ThrowUtils.throwIf(file == null || file.isEmpty(), ErrorCode.PARAMS_ERROR, "文件不能为空");
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN_ERROR);
        ThrowUtils.throwIf(file.getSize() > MAX_FILE_SIZE,
                ErrorCode.PARAMS_ERROR, "文件大小超出500MB限制");
        String suffix = FileUtil.getSuffix(file.getOriginalFilename());
        ThrowUtils.throwIf(!FileConstant.VIDEO_TYPE_LIST.contains(suffix),
                ErrorCode.PARAMS_ERROR, "不支持的视频格式: " + suffix);
        if (spaceId != null) {
            Space space = spaceService.getById(spaceId);
            ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR);
            ThrowUtils.throwIf(space.getTotalSize() + file.getSize() > space.getMaxSize(),
                    ErrorCode.OPERATION_ERROR, "空间容量不足");
            ThrowUtils.throwIf(space.getTotalCount() + 1 > space.getMaxCount(),
                    ErrorCode.OPERATION_ERROR, "空间数量已达上限");
        }
    }

    /**
     * 单视频 VO 构建（对齐 DocumentServiceImpl.buildVO）
     * 差异：🔀 播放 URL 通过策略生成
     */

    /**
     * 构建上传路径前缀
     *
     * @param userId  用户id
     * @param spaceId 空间id
     * @return 路径前缀
     */
    private String buildPathPrefix(Long userId, Long spaceId) {
        // 公共图库的上传到public目录下，而私有空间的上传到private目录下
        String uploadPicPrefix = String.format("public/%s", userId);
        if (spaceId != null) {
            Space space = spaceService.getById(spaceId);
            if (space.getSpaceType() == 1) {
                // 团队空间
                // 团队空间也可以再加校验
                uploadPicPrefix = String.format("teamSpace/%s", spaceId);
            } else {
                // 私有空间
                uploadPicPrefix = String.format("privateSpace/%s", spaceId);
            }
        }
        return uploadPicPrefix;
    }

    /**
     * 单视频 VO 构建（对齐 DocumentServiceImpl.buildVO）
     *
     * @param preloadedTags     预加载的标签（批量场景传值，单查传 null 降级到逐条查）
     * @param preloadedCategory 预加载的分类（同上）
     */
    private VideoVO buildVO(Video video, boolean isPublic, Long viewerId, User prefetchedUser,
                            List<TagVO> preloadedTags, Category preloadedCategory) {
        VideoVO vo = VideoVO.objToVo(video);
        vo.setUrl(null); // 安全：不暴露存储 key

        // 🔀 差异点：播放 URL 由策略生成（FFmpeg → CDN 直链或时间戳鉴权，VOD → PSign）
        vo.setPlayUrl(videoStrategy.generatePlayUrl(video));
        vo.setTranscodeMode(video.getTranscodeMode());
        vo.setTranscodeStatus(video.getTranscodeStatus());

        // 封面图走统一 URL 路由（对齐 DocumentServiceImpl）
        if (StrUtil.isNotBlank(video.getThumbnailUrl())) {
            vo.setThumbnailUrl(fileAccessService.getAccessUrl(video.getThumbnailUrl(), isPublic));
        }

        // 作者信息（对齐 DocumentServiceImpl）
        User user = prefetchedUser;
        if (user == null && video.getUserId() != null) {
            user = userService.getById(video.getUserId());
        }
        if (user != null) {
            vo.setUser(userService.getUserVO(user));
        }

        // 标签：优先用批量预加载，无预加载时降级到逐条查
        if (preloadedTags != null) {
            vo.setTags(preloadedTags);
        } else {
            vo.setTags(resourceTagService.getResourceTags(
                    buildTagQuery(ResourceTypeEnum.VIDEO.getValue(), video.getId())));
        }

        // 分类名称：优先用批量预加载，无预加载时降级到逐条查
        if (preloadedCategory != null) {
            vo.setCategoryName(preloadedCategory.getName());
        } else if (video.getCategoryId() != null) {
            Category category = categoryService.getById(video.getCategoryId());
            if (category != null) {
                vo.setCategoryName(category.getName());
            }
        }
        return vo;
    }

//    /**
//     * 视频是否公开可访问
//     */
//    @Override
//    public boolean isVideoPublic(Video video) {
//        if (video == null) {
//            return false;
//        }
//        return Objects.equals(video.getReviewStatus(), ReviewStatusEnum.PASS.getValue())
//                && ResourceVisibilityEnum.SHARED.getValue().equals(video.getVisibility());
//    }

    /**
     * 构建标签查询请求
     */
    private ResourceTagsQueryRequest buildTagQuery(String targetType, Long targetId) {
        ResourceTagsQueryRequest query = new ResourceTagsQueryRequest();
        query.setTargetType(targetType);
        query.setTargetId(targetId);
        return query;
    }

    /**
     * 每小时扫描等待超过 30 分钟的待转码视频。达到重试上限后标记失败。
     */
    @Scheduled(fixedRate = 3600000)
    @DistributedScheduledLock(key = "video:retryStuckTransCodes", leaseSeconds = 1800) // 转码任务耗时较长，租期给足
    public void retryStuckTransCodes() {
        LocalDateTime stuckBefore = LocalDateTime.now().minusMinutes(30);
        List<Video> stuck = this.list(new LambdaQueryWrapper<Video>()
                .eq(Video::getTranscodeStatus, TranscodeStatusEnum.PENDING.getValue())
                .eq(Video::getTranscodeMode, videoMode)
                .lt(Video::getUpdateTime, stuckBefore));
        stuck.forEach(video -> {
            int retry = Optional.ofNullable(video.getRetryCount()).orElse(0);
            if (retry >= 3) {
                video.setTranscodeStatus(TranscodeStatusEnum.FAILED.getValue());
                log.warn("视频转码失败，超过最大重试次数: videoId={}, title={}", video.getId(), video.getTitle());
            } else {
                video.setRetryCount(retry + 1);
                video.setTranscodeStatus(TranscodeStatusEnum.PENDING.getValue());
            }
            // 保存待重试状态后再派发，且只更新本次扫描时仍待处理的源文件。
            boolean updated = this.lambdaUpdate()
                    .eq(Video::getId, video.getId())
                    .eq(Video::getTranscodeStatus, TranscodeStatusEnum.PENDING.getValue())
                    .eq(Video::getUpdateTime, video.getUpdateTime())
                    .set(Video::getTranscodeStatus, video.getTranscodeStatus())
                    .set(Video::getRetryCount, video.getRetryCount())
                    .update();
            if (updated && retry < 3) {
                videoStrategy.triggerTranscode(video);
            }
        });
        if (!stuck.isEmpty()) {
            log.info("扫描到 {} 个卡住的转码视频，已处理", stuck.size());
        }
    }

    /**
     * 每天清理 24h 前创建但仍为 pending 的记录（用户放弃上传）
     */
    @Scheduled(fixedRate = 86400000)
    @DistributedScheduledLock(key = "video:cleanOrphanPendingVideos", leaseSeconds = 600)
    public void cleanOrphanPendingVideos() {
        LocalDateTime dayBefore = LocalDateTime.now().minusHours(24);
        List<Video> orphans = this.list(new LambdaQueryWrapper<Video>()
                .eq(Video::getTranscodeStatus, TranscodeStatusEnum.PENDING.getValue())
                .eq(Video::getTranscodeMode, videoMode)
                .lt(Video::getCreateTime, dayBefore));

        for (Video v : orphans) {
            // 清理已上传到 COS 的原始文件（如果有的话）
            if (StrUtil.isNotBlank(v.getUrl())) {
                cosManager.deleteObject(v.getUrl());
            }
            this.removeById(v.getId());
        }
        if (!orphans.isEmpty()) {
            log.info("清理孤儿视频 {} 条", orphans.size());
        }
    }

    /**
     * PictureService / DocumentService / VideoService 各自实现此方法
     * 由 WorkflowEventListener.onWorkflowComplete 调用
     * <p>
     * 通过时：reviewStatus=PASS, publishTime=now, visibility 保持 SHARED
     * 拒绝时：reviewStatus=REJECT, visibility 精确回退到 prevVisibility
     *
     * @param resourceId     资源 ID
     * @param approved       是否通过
     * @param prevVisibility 申请前的可见性（拒绝时回退用，可为 null → 回退到空间默认值）
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public void onShareAuditResult(Long videoId, boolean approved, String prevVisibility) {
        Video video = this.getById(videoId);
        if (video == null) {
            log.warn("onShareAuditResult: 视频不存在，可能已被删除: videoId={}", videoId);
            return; // 资源已删除，静默处理
        }

        if (approved) {
            video.setReviewStatus(ReviewStatusEnum.PASS.getValue());
            video.setPublishTime(new Date());
            // visibility 保持 SHARED，不做修改
        } else {
            video.setReviewStatus(ReviewStatusEnum.REJECT.getValue());
            // 精确回退：优先使用申请前保存的 prevVisibility，无则退到空间默认值
            String fallback = (prevVisibility != null)
                    ? prevVisibility
                    : reviewService.resolveDefaultVisibility(video.getSpaceId());
            video.setVisibility(fallback);
        }
        this.updateById(video);
    }

    /**
     * 取消 / 撤销 分享
     *
     * @param bizId          业务ID
     * @param prevVisibility 上一次的视频可见性
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public void onShareCancelled(Long bizId, String prevVisibility) {
        Video video = this.getById(bizId);
        if (video == null) {
            log.warn("onShareCancelled: 视频不存在，可能已被删除: videoId={}", bizId);
            return; // 资源已删除，静默处理
        }

        video.setReviewStatus(ReviewStatusEnum.CANCELED.getValue());
        // 精确回退：优先使用申请前保存的 prevVisibility，无则退到空间默认值
        String fallback = (prevVisibility != null)
                ? prevVisibility
                : reviewService.resolveDefaultVisibility(video.getSpaceId());
        video.setVisibility(fallback);

        this.updateById(video);
    }
}




