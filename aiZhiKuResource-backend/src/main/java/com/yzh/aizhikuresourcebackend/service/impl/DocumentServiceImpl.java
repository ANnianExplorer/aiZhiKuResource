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
import com.yzh.aizhikuresourcebackend.domain.entity.Document;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.DocumentReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.document.DocumentVO;
import com.yzh.aizhikuresourcebackend.domain.vo.document.UploadDocumentResult;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.StpKit;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.manager.upload.document.DocumentPreviewService;
import com.yzh.aizhikuresourcebackend.manager.upload.document.DocumentUploadTemplate;
import com.yzh.aizhikuresourcebackend.mapper.DocumentMapper;
import com.yzh.aizhikuresourcebackend.service.DocumentService;
import com.yzh.aizhikuresourcebackend.service.ResourceTagService;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.BeanUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;
import java.util.concurrent.TimeUnit;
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
    private TransactionTemplate transactionTemplate;
    // Spring 原生就有的事件发布器，无需额外依赖；事件类需自行定义（如 DocumentUploadedEvent）
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;
    // ⚠️ P1 依赖：分布式锁 + 布隆过滤器需要引入 redisson-spring-boot-starter
    // 若暂不引入，见文档顶部「技术组件真实性对照表 · C 段」的降级方案（StringRedisTemplate.setIfAbsent + 空值缓存）
    @Resource
    private RedissonClient redissonClient;

    /**
     * 上传文档
     *
     * @param file    文件
     * @param request 上传请求
     * @param userId  用户id
     * @return DocumentVO
     */
    @Override
    public DocumentVO uploadDocument(MultipartFile file, DocumentUploadRequest request, Long userId) {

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

//            transactionTemplate.execute(status -> {
//                        try {
//                            // 如果是更新文档，就需要删除旧文档
//                            // 拿到key，也就是去掉域名的路径
//                            cosManager.deleteObjectAsync(oldDocument
//                                    .getUrl()
//                                    .replace(
//                                            cosManager.getObjectUrl() + "/",
//                                            "")
//                            );
//                            if (spaceId != null) {
//                                // 更新空间额度信息
//                                // 更新文档应该是 减去旧文档大小，数量不变，除非旧文档大小为0，新文档大小不为0，才加1
//                                boolean update = spaceService.lambdaUpdate()
//                                        .eq(Space::getId, spaceId)
//                                        .setSql("totalSize = totalSize - " + oldDocument.getFileSize())
//                                        .setSql("totalCount = totalCount - 1")
//                                        .update();
//                                ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新空间信息失败");
//                            }
//                        } catch (Exception e) {
//                            log.error("更新空间信息失败, userId={}", userId, e);
//                            throw new BusinessException(ErrorCode.OPERATION_ERROR, "更新空间信息失败");
//                        }
//                        return true;
//                    });
            oldCosKey = oldDocument.getUrl().replace(cosManager.getObjectUrl() + "/", "");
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

        // 4. SHA-256 秒传检查（分布式锁防止并发上传相同文件时重复写记录，§15.1）
        String sha256 = uploadDocumentResult.getSha256();
        RLock lock = redissonClient.getLock(CAS_LOCK_PREFIX + sha256);
        Document persisted; // 持久化文档
        try {
            lock.lock(3, TimeUnit.SECONDS); // 3 秒后自动解锁，防止死锁

            // 5. 判断是否有相同文件（同用户）已存在，若存在则复用 URL，删除新上传的重复 COS 对象
            Document existing = this.getOne(
                    new LambdaQueryWrapper<Document>()
                            .eq(Document::getSha256, sha256)
                            .eq(Document::getUserId, userId)
                            .last("LIMIT 1")
            );
            if (existing != null) {
                // 同用户已有相同文件 → 复用 URL，删除新上传的重复 COS 对象
                cosManager.deleteObjectAsync(uploadDocumentResult.getCosKey());
                return getDocumentVO(existing, userId);
            }
            // 通过事务控制来完成文档保存和空间信息的更新（如果有空间的话）
            Long oldDocumentSize = 0L;
            if (oldDocument != null) {
                oldDocumentSize = oldDocument.getFileSize();
            }
            // 6. DB 落库 + 空间容量更新 + 标签关联（事务内，全部本地操作，快）
            persisted = doPersistUpload(request, userId, uploadDocumentResult, documentId, spaceId, oldDocumentSize, oldCosKey);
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
    private Document doPersistUpload(DocumentUploadRequest request, Long userId, UploadDocumentResult uploadDocumentResult, Long documentId, Long spaceId, Long oldDocumentSize, String oldCosKey) {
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
                doc.setReviewStatus(1); // todo，先改成 1（已通过），后续 审核 功能完善之后 改成 0（待审核）
                doc.setVisibility("shared"); // todo， 先改成 分享，后续 审核 功能完善之后 改成 私密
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
                if (spaceId != null) {
                    // 更新空间额度信息
                    boolean update = spaceService.lambdaUpdate()
                            .eq(Space::getId, spaceId)
                            .setSql("totalSize = totalSize + " + doc.getFileSize() + " - " + oldDocumentSize)
                            // 用 oldDocumentSize == 0 来判断"是否是新文档"不可靠：如果用户上传了一个 0 字节的旧文档（异常场景），oldDocumentSize == 0 为 true，却会错误地 +1。
                            .setSql("totalCount = totalCount + " + (documentId == null ? 1 : 0))
                            .update();
                    ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新空间信息失败");
                }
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
    public void editDocument(DocumentEditRequest request, Long userId) {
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
        document.setVisibility(visibility);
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

        // 添加审核信息
        this.fillReviewInfo(document, userService.getById(userId));
        boolean b = this.updateById(document);
        ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "更新文档失败");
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
        // 保存修改前的标签值用于后续比较（getTags() 返回 Object 类型，存的是 JSON 字符串）
        String oldTagsStr = oldDocument.getTags() != null ? oldDocument.getTags().toString() : null;
        if (StrUtil.isNotBlank(request.getTitle()))       oldDocument.setTitle(request.getTitle());
        if (StrUtil.isNotBlank(request.getDescription())) oldDocument.setDescription(request.getDescription());
        if (request.getCategoryId() != null)              oldDocument.setCategoryId(request.getCategoryId());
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

        // 添加审核信息
        this.fillReviewInfo(oldDocument, userService.getById(adminId));

        // 如果tags更新了，审核信息加上管理员修改了tags
        if (tags != null && !JSONUtil.toJsonStr(tags).equals(oldTagsStr)) {
            oldDocument.setReviewMessage(oldDocument.getReviewMessage() + "\n 同时管理员修改了标签");
        }

        boolean b = this.updateById(oldDocument);
        ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "更新文档失败");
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
//        if (!isPublic) {
//            ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");
//            boolean isOwner = Objects.equals(document.getUserId(), userId);
//            boolean isSpaceMember = document.getSpaceId() != null
//                    && spaceService.isSpaceMember(document.getSpaceId(), userId);
//            ThrowUtils.throwIf(!isOwner && !isSpaceMember,
//                    ErrorCode.NO_AUTH_ERROR, "无权访问该文档");
//        }

        return buildVO(document, isPublic, userId);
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

        // 空间权限校验
        Long spaceId = request.getSpaceId();
        if (spaceId == null) {
            // 说明是公开的资源
            // 那么普通用户就需要过滤条件了
            request.setReviewStatus(DocumentReviewStatusEnum.PASS.getValue());
            request.setBePublic(true);
            request.setVisibility(ResourceVisibilityEnum.SHARED.getValue());
        } else {
            // 需要校验空间权限，通过 sa-token 注解进行校验
            boolean hasPermission = StpKit.SPACE.hasPermission(SpaceUserPermissionConstant.RESOURCE_VIEW);
            ThrowUtils.throwIf(!hasPermission, ErrorCode.NO_AUTH_ERROR);
        }
        Page<Document> page = this.page(new Page<>(current, size), getQueryWrapper(request));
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

        // 获取列表信息
        List<Document> documentList = page.getRecords();
        if (CollUtil.isEmpty(documentList)) {
            return pageVO;
        }
        // 文档列表不为空
        List<DocumentVO> documentVOList = documentList.stream()
                .map(DocumentVO::objToVo).toList();

        // 得到了 vo 列表
        // 批量得到 创建者的信息
        Set<Long> userIdSet = documentList.stream()
                .map(Document::getUserId)
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toSet()); // 去重之后的

        // 根据 userIdSet 去批量查询用户的相关信息，会得到一个Map，key是userId，value是User对象
        Map<Long, List<User>> map = userService.listByIds(userIdSet)
                .stream()
                .collect(Collectors.groupingBy(User::getId, Collectors.toList()));

        // 写入信息
        documentVOList.forEach(documentVO -> {
            Long userId = documentVO.getUserId();
            User user = null;
            if (map.containsKey(userId)) {
                user = map.get(userId).get(0);
            }
            documentVO.setUser(userService.getUserVO(user));
        });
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
            return true;
        });
    }

    /**
     * 文档审核
     *
     * @param documentReviewRequest   审核请求
     * @param adminId   管理员id
     */
    @Override
    public void doDocumentReview(DocumentReviewRequest documentReviewRequest, Long adminId) {
        User loginUser = userService.getById(adminId);
        // 1. 进行参数校验
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");

        Long documentId = documentReviewRequest.getId();
        Integer reviewStatus = documentReviewRequest.getReviewStatus();
        DocumentReviewStatusEnum reviewStatusEnum = DocumentReviewStatusEnum.getEnumByValue(reviewStatus);
        ThrowUtils.throwIf(documentId == null || DocumentReviewStatusEnum.REVIEWING.equals(reviewStatusEnum), ErrorCode.PARAMS_ERROR, "参数错误");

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

    // todo 需要接入 工作流

    /**
     * 申请分享
     *
     * @param documentId 文档id
     * @param userId     用户id
     * @return 分享id
     */
    @Override
    public Long applyShare(Long documentId, Long userId) {
        return 0L;
    }

    /**
     * 分享审核结果回调
     *
     * @param documentId 文档id
     * @param approved   审核结果
     * @param instanceId 实例id
     */
    @Override
    public void onShareAuditResult(Long documentId, boolean approved, Long instanceId) {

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
     * 单文档 VO 构建：URL 替换为安全链接 + 用户信息 + 互动计数 + 标签
     */
    private DocumentVO buildVO(Document doc, boolean isPublic, Long viewerId) {
        DocumentVO vo = DocumentVO.objToVo(doc);
        // 安全 URL 替换
        vo.setUrl(fileAccessService.getAccessUrl(doc.getUrl(), isPublic));
        if (StrUtil.isNotBlank(doc.getThumbnailUrl())) {
            vo.setThumbnailUrl(fileAccessService.getAccessUrl(doc.getThumbnailUrl(), isPublic));
        }
        // 用户信息（缓存友好）
        if (doc.getUserId() != null) {
            User user = userService.getById(doc.getUserId());
            if (user != null) vo.setUser(userService.getUserVO(user));
        }
        // 标签（通过 resource_tag 关联查）
        vo.setTags(resourceTagService.getResourceTags(buildTagQuery(ResourceTypeEnum.DOCUMENT.getValue(), doc.getId())));

        // TODO ⚠️ P1 引入：统一填充互动计数（likeCount/viewCount/commentCount/favoriteCount）。
        // 当前项目已有 resource_interaction / comment / comment_like 三张互动表；
        // 建议新建 InteractionCountService.fillCounts(vo, targetType, targetId, viewerId)
        // 内部走 Redis delta + DB 冷启动兜底，避免每次查询多次穿透 DB。
        // interactionCountService.fillCounts(vo, "document", doc.getId(), viewerId);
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
        //queryWrapper.isNull(isSpace, "reviewerName");// 私有，不需要审核人，则reviewerName为null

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
        // 模糊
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
     * 填充审核信息
     */
    private void fillReviewInfo(Document document, User loginUser) {
        // 如果是私密空间的文档
        if (document.getSpaceId() != null) {
            // 私密空间的文档默认是通过审核的
            document.setReviewStatus(DocumentReviewStatusEnum.PASS.getValue());
            document.setReviewerId(loginUser.getId());
            document.setReviewTime(new Date());
            //document.setReviewerName(loginUser.getUserName()); // todo 先让他为空，为了验证文档管理的tab切换是否能行
            document.setReviewMessage("私密空间文档自动通过");
            return;
        } else {
            // 管理员上传的文档应当是自动过审，而用户上传的文档必须是待审核
            if (userService.isAdmin(loginUser)) {
                document.setReviewStatus(DocumentReviewStatusEnum.PASS.getValue());
                document.setReviewerId(loginUser.getId());
                document.setReviewTime(new Date());
                //document.setReviewerName(loginUser.getUserName());
                document.setReviewMessage("管理员上传自动通过");
            } else {
                // 用户上传的文档默认是待审核状态
                document.setReviewStatus(DocumentReviewStatusEnum.REVIEWING.getValue());
            }
        }
    }
}




