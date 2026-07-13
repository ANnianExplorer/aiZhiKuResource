package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.document.*;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.PictureQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagsQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.*;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.document.DocumentVO;
import com.yzh.aizhikuresourcebackend.domain.vo.document.UploadDocumentResult;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
* @author yzh
* @description 针对表【document(文档资源表)】的数据库操作Service实现
* @createDate 2026-07-07 17:46:17
*/
@Service
@Slf4j
public class DocumentServiceImpl extends ServiceImpl<DocumentMapper, Document> implements DocumentService{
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

    // 秒传去重锁的 key 前缀
    private static final String CAS_LOCK_PREFIX = "aiZhiKu:doc:cas:lock:";
    // Redisson Bloom Filter（防止查询不存在文档的缓存穿透）
    private static final String NOT_EXIST_BLOOM = "aiZhiKu:doc:notExist:bloom";
    /**
     * 上传文档
     * @param file 文件
     * @param request 上传请求
     * @param userId 用户id
     * @return DocumentVO
     */
    @Override
    public DocumentVO uploadDocument(MultipartFile file, DocumentUploadRequest request, Long userId) {

        // 相关校验
        Long spaceId = request.getSpaceId();
        if (spaceId != null) {
            // 1. 参数与空间容量预检（无事务）
            preCheckUpload(file, spaceId, userId);
        }
        // 2. 判断是否是首次 上传
        Long documentId = null;
        if (request.getId() != null) {
            documentId = request.getId();
        }
        Document oldDocument = this.getById(documentId);
        if (oldDocument != null) {
            // 说明是修改文档
            ThrowUtils.throwIf(oldDocument == null, ErrorCode.NOT_FOUND_ERROR);
            // 权限校验根据注解 sa-token 拦截器完成
            // 如果是更新图片，要校验前后的 spaceId 是否一致
            Space oldSpace = spaceService.getById(oldDocument.getSpaceId());
            if (ObjUtil.notEqual(oldSpace.getId(), spaceId)) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "空间不一致，不允许修改文档所属空间");
            }
            // 如果是更新文档，就需要删除旧文档
            // 拿到key，也就是去掉域名的路径
            cosManager.deleteObjectAsync(oldDocument
                    .getUrl()
                    .replace(
                            cosManager.getObjectUrl() + "/",
                            "")
            );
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
                return getDocumentVO(existing.getId(), userId);
            }
            // 通过事务控制来完成图片保存和空间信息的更新（如果有空间的话）
            Long oldDocumentSize = 0L;
            if (oldDocument != null) {
                oldDocumentSize = oldDocument.getFileSize();
            }
            // 6. DB 落库 + 空间容量更新 + 标签关联（事务内，全部本地操作，快）
            persisted = doPersistUpload(request, userId, uploadDocumentResult, documentId, spaceId, oldDocumentSize);
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock(); // 释放锁，原理是 isHoldByCurrentThread() 判断当前线程是否持有锁
        }

        // 7. 事务外副作用：发事件（触发 AI 审核、工作流、Elasticsearch 索引 等）
        // todo 发送事件，需要自定义 DocumentUploadedEvent 类，需自行定义（extends ApplicationEvent 或普通 POJO 均可）
        // applicationEventPublisher.publishEvent(new DocumentUploadedEvent(persisted));
        return getDocumentVO(persisted.getId(), userId);
    }

    /**
     * DB 事务：文档落库 + 空间容量原子累加 + 标签关联
     * 使用 TransactionTemplate 显式控制事务边界，避免与 COS 上传混用注解事务
     */
    private Document doPersistUpload(DocumentUploadRequest request, Long userId, UploadDocumentResult uploadDocumentResult, Long documentId, Long spaceId, Long oldDocumentSize) {
        return transactionTemplate.execute(status -> {
            try {
                // a) 构建文档实体
                Document doc = new Document();
                doc.setUserId(userId);
                doc.setSpaceId(request.getSpaceId());
                doc.setCategoryId(request.getCategoryId());
                doc.setTitle(request.getTitle());
                doc.setDescription(request.getDescription());
                doc.setUrl(uploadDocumentResult.getUrl());
                doc.setThumbnailUrl(uploadDocumentResult.getThumbnailUrl());
                doc.setFileSize(uploadDocumentResult.getFileSize());
                doc.setFileFormat(uploadDocumentResult.getFileFormat());
                doc.setPageCount(uploadDocumentResult.getPageCount());
                doc.setWordCount(uploadDocumentResult.getWordCount());
                doc.setSha256(uploadDocumentResult.getSha256());
                doc.setReviewStatus(0);
                doc.setVisibility("shared"); // todo， 先改成 分享，后续 审核 功能完善之后 改成 私密
                // 冗余分类（§17.9，避免前端二次查询）
                if (request.getCategoryId() != null) {
                    Category cat = categoryService.getById(request.getCategoryId());
                    if (cat != null) doc.setCategoryId(cat.getId());
                }

                if (documentId != null) {
                    // 要加入更多的字段信息
                    doc.setId(documentId);
                    doc.setEditTime(new Date());
                }
                ThrowUtils.throwIf(!this.save(doc), ErrorCode.OPERATION_ERROR, "保存文档失败");
                if (spaceId != null) {
                    // 更新空间额度信息
                    boolean update = spaceService.lambdaUpdate()
                            .eq(Space::getId, spaceId)
                            .setSql("totalSize = totalSize + " + doc.getFileSize() + " - " + oldDocumentSize)
                            .setSql("totalCount = totalCount + " + (oldDocumentSize == 0 ? 1 : 0))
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
     * 编辑文档（仅修改元信息，不涉及文件本身）
     *
     * @param request 编辑请求
     * @param userId  用户id
     */
    @Override
    public void editDocument(DocumentEditRequest request, Long userId) {


//        // c) 标签关联
//        if (CollUtil.isNotEmpty(request.getTagIds())) {
//            resourceTagService.setResourceTags(
//                    "document", doc.getId(), request.getTagIds(), userId);
//        }
    }

    @Override
    public void updateDocument(DocumentUpdateRequest request) {

    }

    /**
     * 获取文档详情（含权限判断）
     *
     * @param id 文档id
     * @param userId 用户id
     * @return DocumentVO
     */
    @Override
    public DocumentVO getDocumentVO(Long id, Long userId) {
        Document document = this.getById(id);
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");

        // 权限判断：公开文档游客可访问；私有文档仅本人/空间成员
        boolean isPublic = DocumentPreviewService.isDocumentPublic(document);
        if (!isPublic) {
            ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");
            boolean isOwner = Objects.equals(document.getUserId(), userId);
            boolean isSpaceMember = document.getSpaceId() != null
                    && spaceService.isSpaceMember(document.getSpaceId(), userId);
            ThrowUtils.throwIf(!isOwner && !isSpaceMember,
                    ErrorCode.NO_AUTH_ERROR, "无权访问该文档");
        }

        return buildVO(document, isPublic, userId);
    }

    @Override
    public Page<DocumentVO> listPublicDocumentVoByPage(DocumentQueryRequest request) {
        return null;
    }

    @Override
    public Page<DocumentVO> listMyDocumentVoByPage(DocumentQueryRequest request, Long userId) {
        return null;
    }

    @Override
    public Page<DocumentVO> listSpaceDocumentVoByPage(DocumentQueryRequest request, Long userId) {
        return null;
    }

    @Override
    public Page<Document> listDocumentByPage(DocumentQueryRequest request) {
        return null;
    }

    @Override
    public void deleteDocument(Long id, Long userId) {

    }

    @Override
    public void deleteDocumentByAdmin(Long id) {

    }

    @Override
    public void doDocumentReview(DocumentReviewRequest request, Long adminId) {

    }

    @Override
    public Long applyShare(Long documentId, Long userId) {
        return 0L;
    }

    @Override
    public void onShareAuditResult(Long documentId, boolean approved, Long instanceId) {

    }


    /**
     * 上传参数与空间容量预检（无事务）
     */
    private void preCheckUpload(MultipartFile file, Long spaceId, Long userId) {
        ThrowUtils.throwIf(file == null || file.isEmpty(), ErrorCode.PARAMS_ERROR, "文件不能为空");
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN_ERROR);

        // 1. 获取空间信息
        Space space = spaceService.getById(spaceId);
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR);

        // 2. 校验空间容量
        ThrowUtils.throwIf(space.getTotalSize() + file.getSize() > space.getMaxSize(), ErrorCode.OPERATION_ERROR, "空间容量不足");
        ThrowUtils.throwIf(space.getTotalCount() + 1 > space.getMaxCount(), ErrorCode.OPERATION_ERROR, "空间容量不足");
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
            }
            // 私有空间
            uploadPicPrefix = String.format("privateSpace/%s", spaceId);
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
     * 构建查询条件（用户端公共列表）—— 强制过滤 reviewStatus=1 && spaceId IS NULL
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

}




