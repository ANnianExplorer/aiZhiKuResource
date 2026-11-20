package com.yzh.aizhikuresourcebackend.controller;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.DeleteRequest;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.document.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Document;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.document.DocumentVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.cache.CacheManager;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmission;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmissionRequest;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadClientIpResolver;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadQuotaService;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadRequestIds;
import com.yzh.aizhikuresourcebackend.manager.upload.document.DocumentPreviewService;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.SpaceUserAuthManager;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.annotation.SaSpaceCheckPermission;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.service.DocumentService;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 文档接口
 *
 * @author yzh
 * @since 2026/4/14
 **/
@RestController
@RequestMapping("/document")
public class DocumentController {

    @Resource
    private DocumentService documentService;

    @Resource
    private UserService userService;

    @Resource
    private CacheManager cacheManager;

    @Resource
    private SpaceService spaceService;

    @Resource
    private SpaceUserAuthManager spaceUserAuthManager;

    @Resource
    private UploadQuotaService uploadQuotaService;

    @Resource
    private UploadClientIpResolver uploadClientIpResolver;

    @Resource
    private DocumentPreviewService documentPreviewService;

    /**
     * 上传文档接口
     *
     * @param multipartFile         文件
     * @param documentUploadRequest 上传文档请求
     * @param request               HTTP 请求
     * @return 文档信息
     */
    @PostMapping("/upload")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_UPLOAD)
    //@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<DocumentVO> uploadDocument(
            @RequestPart("file") MultipartFile multipartFile,
            DocumentUploadRequest documentUploadRequest,
            HttpServletRequest request) {
        Long userId = UserContext.getUserId();
        Long spaceId = documentUploadRequest.getSpaceId();
        User loginUser = userService.getById(userId);
        if (spaceId == null && !userService.isAdmin(loginUser)) {
            // 决策 #18：普通用户直传公共库 → 自动路由到默认私空间
            spaceId = spaceService.findDefaultPrivateSpaceId(loginUser.getId());
            ThrowUtils.throwIf(spaceId == null, ErrorCode.SYSTEM_ERROR,
                    "用户默认私人空间不存在，请联系管理员（存量修复失败）");
            documentUploadRequest.setSpaceId(spaceId);
        }
        UploadAdmission admission = uploadQuotaService.begin(UploadAdmissionRequest.builder()
                .userId(userId)
                .admin(userService.isAdmin(loginUser))
                .requestId(request.getHeader(UploadRequestIds.HEADER))
                .resourceType(ResourceTypeEnum.DOCUMENT.getValue())
                .operation(documentUploadRequest.getId() != null
                        ? UploadOperationEnum.REPLACE : UploadOperationEnum.FILE)
                .targetId(documentUploadRequest.getId())
                .spaceId(documentUploadRequest.getSpaceId())
                .file(multipartFile)
                .fileName(multipartFile.getOriginalFilename())
                .declaredBytes(multipartFile.getSize())
                .sharedSubmission(UploadQuotaService.isSharedSubmission(
                        documentUploadRequest.getVisibility(), documentUploadRequest.getSpaceId()))
                .clientIp(uploadClientIpResolver.resolve(request))
                .build());
        DocumentVO documentVO = documentService.uploadDocument(multipartFile, documentUploadRequest, userId, admission);
        return ResultUtils.success(documentVO);
    }


    /**
     * 删除文档
     */
    @PostMapping("/delete")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_DELETE)
    public BaseResponse<Boolean> deleteDocument(@RequestBody DeleteRequest deleteRequest) {
        if (deleteRequest == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请求参数错误");
        }
        documentService.deleteDocument(deleteRequest.getId(), UserContext.getUserId());
        return ResultUtils.success(true);
    }

    /**
     * 更新文档（仅管理员可用）
     */
    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateDocument(@RequestBody DocumentUpdateRequest documentUpdateRequest) {
        documentService.updateDocument(documentUpdateRequest, UserContext.getUserId());
        return ResultUtils.success(true);
    }

    /**
     * 根据 id 获取文档（仅管理员可用）
     */
    @GetMapping("/get")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Document> getDocumentById(long id) {
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
        // 查询数据库
        Document document = documentService.getById(id);
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR);
        // 获取封装类
        return ResultUtils.success(document);
    }

    /**
     * 根据 id 获取文档（封装类）
     */
    @GetMapping("/get/vo")
    public BaseResponse<DocumentVO> getDocumentVOById(long id) {
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
        // 查询数据库
        // 添加审核过滤
        // 公共图库普通用户只能看到审核通过的文档
        LambdaQueryWrapper<Document> queryWrapper = new LambdaQueryWrapper<Document>()
                .eq(Document::getId, id);
        Document document = documentService.getOne(queryWrapper);
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");
        Long viewerId = UserContext.getUserIdOrNull();
        documentPreviewService.assertDocumentViewable(document, viewerId);
        Long spaceId = document.getSpaceId();
        Space space = spaceId != null ? spaceService.getById(spaceId) : null;
        if (spaceId != null) {
            ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        }
        // 获取权限列表
        User loginUser = viewerId != null ? userService.getById(viewerId) : null;
        List<String> permissionList = spaceUserAuthManager.getPermissionList(space, document.getUserId(), loginUser);
        DocumentVO documentVO = documentService.getDocumentVO(document, viewerId);
        documentVO.setPermissionList(permissionList);
        // 获取封装类
        return ResultUtils.success(documentVO);
    }

    /**
     * 获取文档在线预览 URL（COS CI doc-preview，与下载 url 分离）
     */
    @GetMapping("/preview/url")
    public BaseResponse<String> getDocumentPreviewUrl(long id) {
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserIdOrNull();
        String previewUrl = documentPreviewService.generatePreviewUrl(id, userId);
        ThrowUtils.throwIf(StrUtil.isBlank(previewUrl), ErrorCode.OPERATION_ERROR, "该格式暂不支持在线预览");
        return ResultUtils.success(previewUrl);
    }

    /**
     * 获取文档原文件下载 URL（短效预签名，用户主动点击下载时签发）
     */
    @GetMapping("/download/url")
    public BaseResponse<String> getDocumentDownloadUrl(long id) {
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserIdOrNull();
        String downloadUrl = documentPreviewService.generateDownloadUrl(id, userId);
        ThrowUtils.throwIf(StrUtil.isBlank(downloadUrl), ErrorCode.OPERATION_ERROR, "下载链接生成失败");
        return ResultUtils.success(downloadUrl);
    }

    /**
     * 编辑文档（给用户使用）
     */
    @PostMapping("/edit")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_EDIT)
    public BaseResponse<Boolean> editDocument(@RequestBody DocumentEditRequest documentEditRequest, HttpServletRequest request) {
        documentService.editDocument(documentEditRequest, UserContext.getUserId(),
                uploadClientIpResolver.resolve(request));
        return ResultUtils.success(true);
    }

    /**
     * 分页获取文档（不脱敏，给管理员看）
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<Document>> getDocumentList(@RequestBody DocumentQueryRequest documentQueryRequest) {
        return ResultUtils.success(documentService.listDocumentByPage(documentQueryRequest));
    }

    /**
     * 分页获取文档（脱敏，给用户看）
     */
    @PostMapping("/list/page/vo")
    public BaseResponse<Page<DocumentVO>> getDocumentVOList(@RequestBody DocumentQueryRequest documentQueryRequest) {

        return ResultUtils.success(documentService.listPublicDocumentVoByPage(documentQueryRequest));
    }

    /**
     * Caffeine + Redis 多级缓存获取脱敏文档列表
     */
    @Deprecated
    @PostMapping("/list/page/vo/multiLevelCache")
    public BaseResponse<Page<DocumentVO>> getDocumentVOListByMultiLevelCache(@RequestBody DocumentQueryRequest documentQueryRequest, HttpServletRequest request) {
        // 1. 先从 Caffeine 缓存中获取

        // 2. 如果 Caffeine 缓存中没有，则从 Redis 中获取

        // 3. 如果 Redis 中也没有，则从数据库中获取

        // 4. 将数据保存到 Caffeine 和 Redis 中

        // 5. 返回数据

        return null;
    }

    /**
     * 审核文档
     */
    @PostMapping("/review")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> reviewDocument(@RequestBody DocumentReviewRequest documentReviewRequest) {
        if (documentReviewRequest == null || documentReviewRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        documentService.doDocumentReview(documentReviewRequest, UserContext.getUserId());
        return ResultUtils.success(true);
    }
}
