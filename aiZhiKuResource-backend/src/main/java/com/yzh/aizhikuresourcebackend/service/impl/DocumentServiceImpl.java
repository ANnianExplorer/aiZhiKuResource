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
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.document.*;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagSetRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagsQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Category;
import com.yzh.aizhikuresourcebackend.domain.entity.Document;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowActionTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.document.DocumentVO;
import com.yzh.aizhikuresourcebackend.domain.vo.document.UploadDocumentResult;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagVO;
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
import com.yzh.aizhikuresourcebackend.manager.upload.document.DocumentPreviewService;
import com.yzh.aizhikuresourcebackend.manager.upload.document.DocumentUploadTemplate;
import com.yzh.aizhikuresourcebackend.mapper.DocumentMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceSpaceApplyMapper;
import com.yzh.aizhikuresourcebackend.service.*;
import com.yzh.aizhikuresourcebackend.service.review.ReviewService;
import com.yzh.aizhikuresourcebackend.service.workflow.ReviewWorkflowBridge;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.BeanUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【document(文档资源表)】的数据库操作Service实现
 * @createDate 2026-07-07 17:46:17
 */
@Service
@Slf4j
public class DocumentServiceImpl extends ServiceImpl<DocumentMapper, Document> implements DocumentService {
    // 秒传去重锁的 key 前缀
    private static final String CAS_LOCK_PREFIX = "aiZhiKu:doc:cas:lock:";
    // Redisson Bloom Filter（防止查询不存在文档的缓存穿透）
    private static final String NOT_EXIST_BLOOM = "aiZhiKu:doc:notExist:bloom";
    // 文件大小限制 30 MB
    private static final long MAX_FILE_SIZE = 30 * 1024 * 1024;
    @Resource
    private DocumentUploadTemplate uploadTemplate;
    @Resource
    private CosManager cosManager;
    @Resource
    private ResourceTagService resourceTagService;
    @Resource
    private SpaceService spaceService;
    @Resource
    private UserService userService;
    @Resource
    private CategoryServiceImpl categoryService;
    @Resource
    private FileAccessService fileAccessService;
    @Resource
    private UploadQuotaService uploadQuotaService;
    @Resource
    private TransactionTemplate transactionTemplate;
    // Spring 原生就有的事件发布器，无需额外依赖；事件类需自行定义（如 DocumentUploadedEvent）
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;
    // ⚠️ P1 依赖：分布式锁 + 布隆过滤器需要引入 redisson-spring-boot-starter
    // 若暂不引入，见文档顶部「技术组件真实性对照表 · C 段」的降级方案（StringRedisTemplate.setIfAbsent + 空值缓存）
    @Resource
    private RedissonClient redissonClient;
    @Resource
    private ReviewService reviewService;

    @Lazy
    @Resource
    private WorkflowService workflowService;

    @Resource
    @Lazy
    private ReviewWorkflowBridge reviewWorkflowBridge;

    @Resource
    private CommonCacheManager commonCacheManager;

    @Resource
    private ResourceSpaceApplyMapper resourceSpaceApplyMapper;

    @Resource
    private ResourceExistenceBloomFilter resourceExistenceBloomFilter;

    /**
     * 上传文档
     *
     * @param file    文件
     * @param request 上传请求
     * @param userId  用户id
     * @return DocumentVO
     */
    @Override
    public DocumentVO uploadDocument(MultipartFile file, DocumentUploadRequest request, Long userId,
                                     UploadAdmission admission) {
        final UploadAdmission quota = admission == null ? UploadAdmission.noop() : admission;
        try {
            if (quota.isAlreadyCompleted()) {
                // 同一请求 ID 已成功落库：直接返回原文档，绝不再次写 COS
                Document existing = this.getById(quota.getExistingResourceId());
                ThrowUtils.throwIf(existing == null, ErrorCode.NOT_FOUND_ERROR, "原上传请求对应的文档不存在");
                return getDocumentVO(existing, userId);
            }
            return doUploadDocument(file, request, userId, quota);
        } catch (RuntimeException e) {
            uploadQuotaService.release(quota, "document upload failed: " + e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * 文档上传主流程：额度凭证的确认/释放由 {@link #uploadDocument} 统一收口。
     */
    private DocumentVO doUploadDocument(MultipartFile file, DocumentUploadRequest request, Long userId,
                                        UploadAdmission quota) {

        // 相关校验
        Long spaceId = request.getSpaceId();
        // 1. 参数与空间容量预检（无事务）
        preCheckUpload(file, spaceId, userId);
        // 2. 判断是否是首次 上传
        Long documentId = null;
        if (request.getId() != null) {
            documentId = request.getId();
        }
        Document oldDocument = this.getById(documentId);
        // 提取 key，后续传进 doPersistUpload
        String oldCosKey = null;
        if (documentId != null) {
            // 说明是修改文档
            ThrowUtils.throwIf(oldDocument == null, ErrorCode.NOT_FOUND_ERROR);
            // 权限校验根据注解 sa-token 拦截器完成
            // 如果是更新文档，要校验前后的 spaceId 是否一致
            Long oldSpaceId = oldDocument.getSpaceId();
            if (ObjUtil.notEqual(oldSpaceId, spaceId)) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "空间不一致，不允许修改文档所属空间");
            }
            oldCosKey = oldDocument.getUrl().replace(cosManager.getObjectUrl() + "/", "");
        }

        // 超时预占恢复：先清理上一轮可能已写入的孤儿对象
        if (StrUtil.isNotBlank(quota.getPreviousObjectKey())) {
            cosManager.deleteObjectQuietly(quota.getPreviousObjectKey());
        }
        // 3. 上传文档 到 COS，事务外
        String pathPrefix = buildPathPrefix(userId, spaceId);
        UploadDocumentResult uploadDocumentResult;
        try {
            uploadDocumentResult = uploadTemplate.uploadDocument(file, pathPrefix);
        } catch (Exception e) {
            log.error("文档 COS 上传失败, userId={}", userId, e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "上传文档失败");
        }
        uploadQuotaService.markObjectKey(quota, uploadDocumentResult.getCosKey());

        // 4. SHA-256 秒传检查（分布式锁防止并发上传相同文件时重复写记录，§15.1）
        String sha256 = uploadDocumentResult.getSha256();
        RLock lock = redissonClient.getLock(CAS_LOCK_PREFIX + sha256);
        Document persisted; // 持久化文档
        try {
            // lock.lock(3, TimeUnit.SECONDS); // 3 秒后自动解锁，防止死锁
            /**
             不传 leaseTime → 触发 Redisson 看门狗机制：每 10s（默认 lockWatchdogTimeout/3）自动续期一次，
             只要持锁线程还活着（没有崩溃/长时间阻塞），锁就不会因为业务耗时较长而提前释放；
             即便进程真的崩溃，看门狗线程也会随之停止，锁最终仍会在 lockWatchdogTimeout（默认 30s）后自动释放，不会死锁
             **/
            lock.lock();
            // 5. 判断是否有相同文件（同用户）已存在，若存在则复用 URL，删除新上传的重复 COS 对象
            // Document/Video 去重漏 spaceId → 跨空间上传被堵死（Bug 修复）Document 和 Video 的上传去重逻辑都只匹配 `sha256/md5 + userId`，缺少 `spaceId` 条件
            Document existing = this.getOne(
                    new LambdaQueryWrapper<Document>()
                            .eq(Document::getSha256, sha256)
                            .eq(Document::getUserId, userId)
                            .eq(spaceId != null, Document::getSpaceId, spaceId)    // 有空间 → 同空间去重
                            .isNull(spaceId == null, Document::getSpaceId)           // 公共库 → IS NULL 去重
                            .last("LIMIT 1")
            );
            if (existing != null) {
                // 同用户已有相同文件 → 复用 URL，删除新上传的重复 COS 对象；本次未产生新资源，退还不消耗额度
                cosManager.deleteObjectAsync(uploadDocumentResult.getCosKey());
                uploadQuotaService.release(quota, "duplicate file reuse");
                return getDocumentVO(existing, userId);
            }
            // 通过事务控制来完成文档保存和空间信息的更新（如果有空间的话）
            Long oldDocumentSize = 0L;
            if (oldDocument != null) {
                oldDocumentSize = oldDocument.getFileSize();
            }
            // 6. DB 落库 + 空间容量更新 + 标签关联（事务内，全部本地操作，快）
            persisted = doPersistUpload(request, userId, uploadDocumentResult, documentId, spaceId, oldDocumentSize,
                    oldCosKey, quota);

            // ↓ 新增：失效资源信息缓存（新上传无旧缓存，invalidate 无害）
            commonCacheManager.invalidate(
                    CommonCacheManager.CACHE_RESOURCE_INFO,
                    ResourceTypeEnum.DOCUMENT.getValue() + ":" + persisted.getId(),
                    CommonCacheManager.CacheLevel.BOTH
            );
            // ↑ 新增: 布隆过滤器登记，避免查询"确实不存在"的资源 ID 时反复穿透缓存打到 DB。
            resourceExistenceBloomFilter.register(ResourceTypeEnum.DOCUMENT.getValue(), persisted.getId());
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock(); // 释放锁，原理是 isHoldByCurrentThread() 判断当前线程是否持有锁
        }

        // 7. 事务外副作用：发事件（触发 AI 审核、工作流、Elasticsearch 索引 等）
        // todo 发送事件，需要自定义 DocumentUploadedEvent 类，需自行定义（extends ApplicationEvent 或普通 POJO 均可）
        // applicationEventPublisher.publishEvent(new DocumentUploadedEvent(persisted));
        return getDocumentVO(persisted, userId);
    }

    /**
     * DB 事务：文档落库 + 空间容量原子累加 + 标签关联
     * 使用 TransactionTemplate 显式控制事务边界，避免与 COS 上传混用注解事务
     */
    private Document doPersistUpload(DocumentUploadRequest request, Long userId, UploadDocumentResult uploadDocumentResult,
                                     Long documentId, Long spaceId, Long oldDocumentSize, String oldCosKey,
                                     UploadAdmission quota) {
        return transactionTemplate.execute(status -> {
            try {
                // a) 构建文档实体
                Document doc = new Document();
                doc.setUserId(userId);
                doc.setSpaceId(request.getSpaceId());
                doc.setTitle(request.getTitle());
                doc.setUrl(uploadDocumentResult.getUrl());
                doc.setThumbnailUrl(uploadDocumentResult.getThumbnailUrl());
                doc.setFileSize(uploadDocumentResult.getFileSize());
                doc.setFileFormat(uploadDocumentResult.getFileFormat());
                doc.setPageCount(uploadDocumentResult.getPageCount());
                doc.setWordCount(uploadDocumentResult.getWordCount());
                doc.setSha256(uploadDocumentResult.getSha256());
                // 设置可见性：上传请求中的 visibility 优先，否则按空间类型取默认值
                if (StrUtil.isNotBlank(request.getVisibility())) {
                    String vis = request.getVisibility();
                    ThrowUtils.throwIf(!ResourceVisibilityEnum.getValues().contains(vis),
                            ErrorCode.PARAMS_ERROR, "visibility 非法值");
                    reviewService.validateVisibility(vis, spaceId);
                    doc.setVisibility(vis);
                } else {
                    doc.setVisibility(reviewService.resolveDefaultVisibility(spaceId));
                }
                User loginUser = userService.getById(userId);
                reviewService.fillReviewInfo(doc, loginUser);
                if (documentId != null) {
                    // 要加入更多的字段信息
                    doc.setId(documentId);
                    doc.setEditTime(new Date());
                    // 事务提交后才删旧 COS 文件，保证 DB 回滚时文件不会丢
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
                boolean b = this.saveOrUpdate(doc);
                ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "保存文档失败");
                // 与资源落库同一事务：结算实际字节
                uploadQuotaService.confirm(quota, doc.getFileSize() == null ? 0L : doc.getFileSize(), doc.getId());
                if (spaceId != null) {
                    // 更新空间额度信息
//                    boolean update = spaceService.lambdaUpdate()
//                            .eq(Space::getId, spaceId)
//                            .setSql("totalSize = totalSize + " + doc.getFileSize() + " - " + oldDocumentSize)
//                            // 用 oldDocumentSize == 0 来判断"是否是新文档"不可靠：如果用户上传了一个 0 字节的旧文档（异常场景），oldDocumentSize == 0 为 true，却会错误地 +1。
//                            .setSql("totalCount = totalCount + " + (documentId == null ? 1 : 0))
//                            .update();
                    long deltaBytes = doc.getFileSize() - oldDocumentSize;
                    int deltaCount = documentId == null ? 1 : 0;

                    // 关键改动：容量校验 + 累加更新合并为一条原子 SQL，
                    // WHERE totalSize + delta <= maxSize 保证并发上传时不会突破容量上限
                    boolean spaceUpdated = spaceService.updateSpaceUsedSize(spaceId, deltaBytes, deltaCount);
                    // 事务内抛异常自动回滚文档落库，事务外由上层 catch 触发 COS 对象清理
                    ThrowUtils.throwIf(!spaceUpdated, ErrorCode.OPERATION_ERROR, "空间容量不足，上传失败");
                }
                // ② 事务提交之后再触发工作流创建判断（内部会检查 reviewStatus 是否为 REVIEWING，非 REVIEWING 直接 no-op）
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        reviewWorkflowBridge.bridgeAfterCommit(doc, userId, null);
                    }
                });
                return doc;
            } catch (Exception e) {
                status.setRollbackOnly();
                // 事务回滚时补偿删除 COS 对象（避免僵尸文件）
                cosManager.deleteObjectAsync(uploadDocumentResult.getCosKey());
                if (e instanceof BusinessException) throw (BusinessException) e;
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "保存文档失败");
            }
        });
    }


    /**
     * 编辑文档（仅修改元信息，不涉及文件本身）  -- 用户
     *
     * @param request 编辑请求
     * @param userId  用户id
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void editDocument(DocumentEditRequest request, Long userId, String clientIp) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "参数为空");
        Long id = request.getId();
        String title = request.getTitle();
        String description = request.getDescription();
        Long categoryId = request.getCategoryId();
        List<String> tags = request.getTags();
        String visibility = request.getVisibility();
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMS_ERROR, "文档id不能为空");
        Document document = this.getById(id);
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");

        // ① 必须在修改 visibility 之前捕获旧值
        final String prevVisibility = document.getVisibility();

        ThrowUtils.throwIf(!Objects.equals(document.getUserId(), userId), ErrorCode.NO_AUTH_ERROR, "无权限");
        // 更新文档元信息
        document.setTitle(title);
        document.setDescription(description);
        document.setCategoryId(categoryId);
        document.setEditTime(new Date());
        ThrowUtils.throwIf(
                StrUtil.isNotBlank(visibility)
                        && !ResourceVisibilityEnum.getValues().contains(visibility),
                ErrorCode.PARAMS_ERROR, "visibility 非法值"
        );
        if (StrUtil.isNotBlank(visibility)) {
            reviewService.validateVisibility(visibility, document.getSpaceId());
            document.setVisibility(visibility);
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
                    .resourceType(ResourceTypeEnum.DOCUMENT.getValue())
                    .operation(UploadOperationEnum.EDIT_TO_SHARED)
                    .targetId(id)
                    .spaceId(document.getSpaceId())
                    .fingerprintSource("document:" + id + ":" + visibility)
                    .sharedSubmission(true)
                    .clientIp(clientIp)
                    .build());
        } else {
            quota = UploadAdmission.noop();
        }

        try {
            // 更新标签
            if (tags != null) {
                ResourceTagSetRequest resourceTagSetRequest = new ResourceTagSetRequest();
                resourceTagSetRequest.setTargetType(ResourceTypeEnum.DOCUMENT.getValue());
                resourceTagSetRequest.setTargetId(id);
                resourceTagSetRequest.setTags(tags);
                resourceTagService.setResourceTags(
                        resourceTagSetRequest,
                        userId
                );
                document.setTags(JSONUtil.toJsonStr(tags));
            }

            // 添加审核信息（编辑场景：传 prevVisibility 避免已审核通过的资源被重新打回 REVIEWING）
            reviewService.fillReviewInfo(document, userService.getById(userId), prevVisibility);
            transactionTemplate.execute(status -> {
                boolean ok = this.updateById(document);
                ThrowUtils.throwIf(!ok, ErrorCode.OPERATION_ERROR, "编辑文档失败");
                // 与编辑落库同一事务：转公开申请额度恰好结算一次
                uploadQuotaService.confirm(quota, 0L, id);
                return true;
            });

            // ② 事务提交之后再触发工作流创建判断（内部会检查 reviewStatus 是否为 REVIEWING，非 REVIEWING 直接 no-op）
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    reviewWorkflowBridge.bridgeAfterCommit(document, userId, prevVisibility);
                }
            });
            // 新增：失效资源信息缓存
            commonCacheManager.invalidate(
                    CommonCacheManager.CACHE_RESOURCE_INFO,
                    ResourceTypeEnum.DOCUMENT.getValue() + ":" + document.getId(),
                    CommonCacheManager.CacheLevel.BOTH
            );
        } catch (RuntimeException e) {
            uploadQuotaService.release(quota, "document edit-to-shared failed: " + e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * 更新文档元信息（仅修改元信息，不涉及文件本身）  -- 管理员
     * 仅管理员可操作
     *
     * @param request 更新请求
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDocument(DocumentUpdateRequest request, Long adminId) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "参数为空");
        Long id = request.getId();
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMS_ERROR, "文档id不能为空");
        Document oldDocument = this.getById(id);
        ThrowUtils.throwIf(oldDocument == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");

        // ① 必须在修改 visibility 之前捕获旧值
        final String prevVisibility = oldDocument.getVisibility();

        // 保存修改前的标签值用于后续比较（getTags() 返回 Object 类型，存的是 JSON 字符串）
        String oldTagsStr = oldDocument.getTags() != null ? oldDocument.getTags().toString() : null;
        if (StrUtil.isNotBlank(request.getTitle())) oldDocument.setTitle(request.getTitle());
        if (StrUtil.isNotBlank(request.getDescription())) oldDocument.setDescription(request.getDescription());
        if (request.getCategoryId() != null) oldDocument.setCategoryId(request.getCategoryId());
        List<String> tags = request.getTags();
        // 更新标签
        if (tags != null) {
            ResourceTagSetRequest resourceTagSetRequest = new ResourceTagSetRequest();
            resourceTagSetRequest.setTargetType(ResourceTypeEnum.DOCUMENT.getValue());
            resourceTagSetRequest.setTargetId(request.getId());
            resourceTagSetRequest.setTags(tags);
            resourceTagService.setResourceTags(
                    resourceTagSetRequest,
                    adminId
            );
            oldDocument.setTags(JSONUtil.toJsonStr(tags));
        }
        oldDocument.setEditTime(new Date());

        // 添加审核信息（编辑场景：传 prevVisibility 避免已审核通过的资源被重新打回 REVIEWING）
        reviewService.fillReviewInfo(oldDocument, userService.getById(adminId), prevVisibility);

        // 如果tags更新了，审核信息加上管理员修改了tags
        if (tags != null && !JSONUtil.toJsonStr(tags).equals(oldTagsStr)) {
            oldDocument.setReviewMessage(oldDocument.getReviewMessage() + "\n 同时管理员修改了标签");
        }

        transactionTemplate.execute(status -> {
            boolean ok = this.updateById(oldDocument);
            ThrowUtils.throwIf(!ok, ErrorCode.OPERATION_ERROR, "编辑文档失败");
            return true;
        });

        // ② 事务提交之后再触发工作流创建判断（内部会检查 reviewStatus 是否为 REVIEWING，非 REVIEWING 直接 no-op）
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                reviewWorkflowBridge.bridgeAfterCommit(oldDocument, adminId, prevVisibility);
            }
        });
        // 新增：失效资源信息缓存
        commonCacheManager.invalidate(
                CommonCacheManager.CACHE_RESOURCE_INFO,
                ResourceTypeEnum.DOCUMENT.getValue() + ":" + oldDocument.getId(),
                CommonCacheManager.CacheLevel.BOTH
        );
    }

    /**
     * 获取文档详情（含权限判断）
     *
     * @param id     文档id
     * @param userId 用户id
     * @return DocumentVO
     */
    @Override
    public DocumentVO getDocumentVO(Document document, Long userId) {
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");

        // 权限判断：公开文档游客可访问；私有文档仅本人/空间成员
        boolean isPublic = DocumentPreviewService.isDocumentPublic(document);
        // 已经在 cotroller 中通过 StpKit.SPACE.hasPermission(SpaceUserPermissionConstant.RESOURCE_VIEW) 进行权限校验

        return buildVO(document, isPublic, userId, null, null, null);
    }

    /**
     * 获取公开文档列表（分页） -- 脱敏用户使用
     *
     * @param request 查询参数
     * @return 分页结果
     */
    @Override
    public Page<DocumentVO> listPublicDocumentVoByPage(DocumentQueryRequest request) {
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
            // 首页/公共广场：公共库 + 各空间已共享且审核通过的文档（不设 bePublic，避免排除空间内共享文档）
            request.setReviewStatus(ReviewStatusEnum.PASS.getValue());
            request.setVisibility(ResourceVisibilityEnum.SHARED.getValue());
        } else if (!hasSpaceView) {
            // 匿名或无空间权限：仅可看该空间内已共享且审核通过的文档
            request.setReviewStatus(ReviewStatusEnum.PASS.getValue());
            request.setVisibility(ResourceVisibilityEnum.SHARED.getValue());
        }
        // else：空间成员，保留请求原条件，可查看空间内全部文档

        // 空间成员：临时清空 spaceId，避免 getQueryWrapper 加无条件 WHERE spaceId = X 导致 OR 共享资源被滤掉
        if (spaceId != null && hasSpaceView) {
            request.setSpaceId(null);
        }
        QueryWrapper<Document> queryWrapper = getQueryWrapper(request);
        if (spaceId != null && hasSpaceView) {
            List<Long> sharedInIds = resourceSpaceApplyMapper.selectSharedBizIds(
                    ResourceTypeEnum.DOCUMENT.getValue(), spaceId, WorkFlowActionTypeEnum.APPROVE.getValue());
            if (!sharedInIds.isEmpty()) {
                queryWrapper.and(w -> w
                        .eq("spaceId", spaceId)
                        .or().in("id", sharedInIds));
            } else {
                queryWrapper.eq("spaceId", spaceId);
            }
        }
        Page<Document> page = this.page(new Page<>(current, size), queryWrapper);
        Page<DocumentVO> voPage = this.getDocumentVOPage(page, request);
        return voPage;
    }

    /**
     * 获取文档列表（VO）
     *
     * @param request 搜索参数
     * @return 分页结果
     */
    private Page<DocumentVO> getDocumentVOPage(Page<Document> page, DocumentQueryRequest request) {
        Page<DocumentVO> pageVO = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());

        List<Document> documentList = page.getRecords();
        if (CollUtil.isEmpty(documentList)) {
            return pageVO;
        }

        Set<Long> userIdSet = documentList.stream()
                .map(Document::getUserId)
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toSet());
        Map<Long, User> userMap = userService.listByIds(userIdSet)
                .stream()
                .collect(Collectors.toMap(User::getId, user -> user, (a, b) -> a));

        // 批量查标签，避免N +1 问题
        List<Long> documentIds = documentList.stream()
                .map(Document::getId)
                .filter(Objects::nonNull)
                .toList();

        Map<Long, List<TagVO>> tagMap = resourceTagService.getResourceTagsBatch(ResourceTypeEnum.DOCUMENT.getValue(), documentIds);

        // 批量查询 分类信息
        Set<Long> categoryIds = documentList.stream()
                .map(Document::getCategoryId)
                .filter(Objects::nonNull)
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
        List<DocumentVO> documentVOList = documentList.stream()
                .map(doc -> buildVO(
                        doc,
                        DocumentPreviewService.isDocumentPublic(doc),
                        viewerId,
                        userMap.get(doc.getUserId()),
                        tagMap.get(doc.getId()),
                        categoryMap.get(doc.getCategoryId())
                ))
                .toList();

        pageVO.setRecords(documentVOList);
        return pageVO;
    }

    /**
     * 获取文档列表（分页） -- 管理员后台使用
     *
     * @param request 查询参数
     * @return 分页结果
     */
    @Override
    public Page<Document> listDocumentByPage(DocumentQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "参数为空");
        int current = request.getCurrent();
        int size = request.getPageSize();
        QueryWrapper<Document> queryWrapper = this.getQueryWrapper(request);
        Page<Document> page = this.page(new Page<>(current, size), queryWrapper);
        return page;
    }

    /**
     * 删除文档
     *
     * @param id     文档id
     * @param userId 用户id
     */
    @Override
    public void deleteDocument(Long id, Long userId) {
        // 判断是否存在
        Document oldDocument = this.getById(id);
        ThrowUtils.throwIf(oldDocument == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");
        // 校验权限，已经改为Sa-Token注解进行校验
        // this.checkDocumentSpaceAuth(loginUser, oldDocument);

        // 5. 通过事务控制来完成删除和空间信息的更新（如果有空间的话）
        transactionTemplate.execute(status -> {
            // 操作数据库
            boolean result = this.removeById(id);
            ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "删除文档失败");
            if (oldDocument.getSpaceId() != null) {
                // 更新空间额度信息
                boolean update = spaceService.lambdaUpdate()
                        .eq(Space::getId, oldDocument.getSpaceId())
                        .setSql("totalSize = totalSize - " + oldDocument.getFileSize())
                        .setSql("totalCount = totalCount - 1")
                        .update();
                ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新空间信息失败");
            }

            // 事务提交后再删文件
            final String cosKey = oldDocument.getUrl().replace(cosManager.getObjectUrl() + "/", "");
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cosManager.deleteObjectAsync(cosKey);
                }
            });
            // todo 更新 分类-标签-互动 中的资源相关信息，后续可以考虑优化一下
            // 删除相关的 资源 ，一些计数器和数据库记录就需要变更
            // 事务提交后再联动取消工作流（见下方 transactionTemplate.execute 返回处），避免事务未提交时资源查询不到
            return true;
        });
        // 新增：失效资源信息缓存（资源已删除，避免后续命中脏缓存）
        commonCacheManager.invalidate(
                CommonCacheManager.CACHE_RESOURCE_INFO,
                ResourceTypeEnum.DOCUMENT.getValue() + ":" + id,
                CommonCacheManager.CacheLevel.LOCAL
        );
        // 资源已物理删除，联动取消其可能存在的在途审核工作流，避免审核队列出现"僵尸审核"
        // 详见 Z-plan/D-upgrade/audit 审查报告 §2.4
        workflowService.cancelPendingWorkflow(ResourceTypeEnum.DOCUMENT.getValue(), id, "资源已删除");
    }

    /**
     * 文档审核
     *
     * @param documentReviewRequest 审核请求
     * @param adminId               管理员id
     */
    @Override
    public void doDocumentReview(DocumentReviewRequest documentReviewRequest, Long adminId) {
        User loginUser = userService.getById(adminId);
        // 1. 进行参数校验
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");

        Long documentId = documentReviewRequest.getId();
        Integer reviewStatus = documentReviewRequest.getReviewStatus();
        ReviewStatusEnum reviewStatusEnum = ReviewStatusEnum.getEnumByValue(reviewStatus);
        ThrowUtils.throwIf(documentId == null || ReviewStatusEnum.REVIEWING.equals(reviewStatusEnum), ErrorCode.PARAMS_ERROR, "参数错误");

        // 2. 获取文档信息
        Document oldDocument = this.getById(documentId);
        ThrowUtils.throwIf(oldDocument == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");


        // 3. 请勿重复审核
        if (reviewStatus.equals(oldDocument.getReviewStatus())) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "请勿重复审核");
        }

        // 4. 管理员审核
        Document document = new Document();
        BeanUtils.copyProperties(documentReviewRequest, document);
        document.setReviewerId(loginUser.getId());
        //document.setReviewerName(loginUser.getUserName());
        document.setReviewTime(new Date());
        boolean review = this.updateById(document);

        ThrowUtils.throwIf(!review, ErrorCode.OPERATION_ERROR, "文档审核失败");

    }

    /**
     * 上传参数与空间容量预检（无事务）
     */
    private void preCheckUpload(MultipartFile file, Long spaceId, Long userId) {
        ThrowUtils.throwIf(file == null || file.isEmpty(), ErrorCode.PARAMS_ERROR, "文件不能为空");
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN_ERROR);

        // 校验文件大小
        ThrowUtils.throwIf(file.getSize() > MAX_FILE_SIZE, ErrorCode.PARAMS_ERROR, "文件大小超出30MB限制");
        // 校验文件类型
        // 当前文件后缀
        String suffix = FileUtil.getSuffix(file.getOriginalFilename());
        ThrowUtils.throwIf(!FileConstant.FILE_TYPE_LIST.contains(suffix), ErrorCode.PARAMS_ERROR, "文件类型不支持");

        if (spaceId != null) {
            // 1. 获取空间信息
            Space space = spaceService.getById(spaceId);
            ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR);

            // 2. 校验空间容量
            ThrowUtils.throwIf(space.getTotalSize() + file.getSize() > space.getMaxSize(), ErrorCode.OPERATION_ERROR, "空间容量不足");
            ThrowUtils.throwIf(space.getTotalCount() + 1 > space.getMaxCount(), ErrorCode.OPERATION_ERROR, "空间容量不足");
        }
    }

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
     * 单文档 VO 构建：用户端不返回原文件下载 url，预览/下载走独立接口按需签发
     * * @param preloadedTags     预加载的标签（批量场景传值，单查传 null 降级到逐条查）
     * * @param preloadedCategory 预加载的分类（同上）
     */
    private DocumentVO buildVO(Document doc, boolean isPublic, Long viewerId, User prefetchedUser, List<TagVO> preloadedTags, Category preloadedCategory) {
        DocumentVO vo = DocumentVO.objToVo(doc);
        vo.setUrl(null);
        vo.setPreviewUrl(null);
        if (StrUtil.isNotBlank(doc.getThumbnailUrl())) {
            vo.setThumbnailUrl(fileAccessService.getAccessUrl(doc.getThumbnailUrl(), isPublic));
        }
        User user = prefetchedUser;
        if (user == null && doc.getUserId() != null) {
            user = userService.getById(doc.getUserId());
        }
        if (user != null) {
            vo.setUser(userService.getUserVO(user));
        }
        vo.setTags(
                preloadedTags != null ?
                        preloadedTags :
                        resourceTagService.getResourceTags(
                                buildTagQuery(ResourceTypeEnum.DOCUMENT.getValue(), doc.getId())
                        )
        );
        if (doc.getCategoryId() != null) {
            Category category = preloadedCategory != null ? preloadedCategory : categoryService.getById(doc.getCategoryId());
            if (category != null) {
                vo.setCategoryName(category.getName());
            }
        }
        return vo;
    }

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
     * 构建查询条件
     */
    private QueryWrapper<Document> getQueryWrapper(DocumentQueryRequest documentQueryRequest) {
        QueryWrapper<Document> queryWrapper = new QueryWrapper<>();
        if (documentQueryRequest == null) {
            return queryWrapper;
        }
        Long id = documentQueryRequest.getId();
        String title = documentQueryRequest.getTitle();
        String searchText = documentQueryRequest.getSearchText();
        String fileFormat = documentQueryRequest.getFileFormat();
        Long categoryId = documentQueryRequest.getCategoryId();
        List<String> tags = documentQueryRequest.getTags();
        Integer reviewStatus = documentQueryRequest.getReviewStatus();
        Long spaceId = documentQueryRequest.getSpaceId();
        Long userId = documentQueryRequest.getUserId();
        Date startTime = documentQueryRequest.getStartTime();
        Date endTime = documentQueryRequest.getEndTime();
        String sortField = documentQueryRequest.getSortField();
        String sortOrder = documentQueryRequest.getSortOrder();

        // 所属判断
        boolean isPublic = documentQueryRequest.isBePublic();
        boolean isSpace = documentQueryRequest.isBeSpace();
        String visibility = documentQueryRequest.getVisibility();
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
    public void onShareAuditResult(Long documentId, boolean approved, String prevVisibility) {
        Document document = this.getById(documentId);
        if (document == null) {
            log.warn("onShareAuditResult: 文档不存在，可能已被删除: documentId={}", documentId);
            return; // 资源已删除，静默处理
        }

        if (approved) {
            document.setReviewStatus(ReviewStatusEnum.PASS.getValue());
            document.setPublishTime(new Date());
            // visibility 保持 SHARED，不做修改
        } else {
            document.setReviewStatus(ReviewStatusEnum.REJECT.getValue());
            // 精确回退：优先使用申请前保存的 prevVisibility，无则退到空间默认值
            String fallback = (prevVisibility != null)
                    ? prevVisibility
                    : reviewService.resolveDefaultVisibility(document.getSpaceId());
            document.setVisibility(fallback);
        }
        this.updateById(document);
    }

    /**
     * 取消 / 撤销 分享
     *
     * @param bizId          业务ID
     * @param prevVisibility 上一次的文档可见性
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public void onShareCancelled(Long bizId, String prevVisibility) {
        Document document = this.getById(bizId);
        if (document == null) {
            log.warn("onShareCancelled: 文档不存在，可能已被删除: documentId={}", bizId);
            return; // 资源已删除，静默处理
        }

        document.setReviewStatus(ReviewStatusEnum.CANCELED.getValue());
        // 精确回退：优先使用申请前保存的 prevVisibility，无则退到空间默认值
        String fallback = (prevVisibility != null)
                ? prevVisibility
                : reviewService.resolveDefaultVisibility(document.getSpaceId());
        document.setVisibility(fallback);

        this.updateById(document);
    }
}




