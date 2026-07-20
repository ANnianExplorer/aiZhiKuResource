package com.yzh.aizhikuresourcebackend.manager.upload.document;

import cn.hutool.core.util.StrUtil;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.domain.entity.Document;
import com.yzh.aizhikuresourcebackend.domain.enums.DocumentReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.StpKit;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.service.DocumentService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * 文档预览服务 — 预览/下载 URL 生成与访问鉴权的统一入口
 */
@Service
@Slf4j
public class DocumentPreviewService {

    @Lazy
    @Resource
    private DocumentService documentService;

    @Resource
    private FileAccessService fileAccessService;

    /**
     * 校验当前用户是否可查看文档（与 DocumentController.get/vo 一致）
     */
    public void assertDocumentViewable(Document document, Long viewerId) {
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");
        boolean isDocumentPublic = isDocumentPublic(document);
        boolean isOwner = viewerId != null && Objects.equals(document.getUserId(), viewerId);
        Long spaceId = document.getSpaceId();
        if (spaceId == null) {
            ThrowUtils.throwIf(!isDocumentPublic, ErrorCode.NO_AUTH_ERROR, "文档未公开");
            return;
        }
        boolean hasPermission = StpKit.SPACE.hasPermission(SpaceUserPermissionConstant.RESOURCE_VIEW);
        ThrowUtils.throwIf(!hasPermission && !isDocumentPublic && !isOwner, ErrorCode.NO_AUTH_ERROR);
    }

    /**
     * 按文档实体解析下载 URL（不做权限校验，调用方须已鉴权）
     */
    public String resolveDownloadUrl(Document document, boolean isPublic) {
        if (document == null || StrUtil.isBlank(document.getUrl())) {
            return null;
        }
        return fileAccessService.getAccessUrl(document.getUrl(), isPublic);
    }

    /**
     * 生成文档下载 URL（含权限校验，供独立下载接口使用）
     */
    public String generateDownloadUrl(Long documentId, Long userId) {
        ThrowUtils.throwIf(documentId == null, ErrorCode.PARAMS_ERROR);
        Document document = documentService.getById(documentId);
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");
        assertDocumentViewable(document, userId);
        return resolveDownloadUrl(document, isDocumentPublic(document));
    }

    /**
     * 按文档实体解析预览 URL（不做权限校验，调用方须已鉴权）
     */
    public String resolvePreviewUrl(Document document, boolean isPublic) {
        if (document == null || StrUtil.isBlank(document.getUrl())) {
            return null;
        }
        String suffix = StrUtil.blankToDefault(document.getFileFormat(), "").toLowerCase();
        if (FileConstant.DOC_CI_PREVIEW_TYPE_LIST.contains(suffix)) {
            return fileAccessService.getDocPreviewUrl(document.getUrl());
        }
        if (FileConstant.TXT.equals(suffix) || FileConstant.MD.equals(suffix)) {
            // 公开走 CDN，私有走短效预签名（30min，仅用于预览场景）
            return isPublic
                    ? fileAccessService.getAccessUrl(document.getUrl(), true)
                    : fileAccessService.getPreviewUrl(document.getUrl());
        }
        return null;
    }

    /**
     * 生成文档预览 URL（含权限校验，供独立预览接口使用）
     */
    public String generatePreviewUrl(Long documentId, Long userId) {
        ThrowUtils.throwIf(documentId == null, ErrorCode.PARAMS_ERROR);
        Document document = documentService.getById(documentId);
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");
        assertDocumentViewable(document, userId);
        return resolvePreviewUrl(document, isDocumentPublic(document));
    }

    /**
     * 判断文档是否对游客公开（审核通过 + visibility=shared，含空间内已共享文档）
     */
    public static boolean isDocumentPublic(Document doc) {
        if (doc == null) {
            return false;
        }
        return Objects.equals(doc.getReviewStatus(), DocumentReviewStatusEnum.PASS.getValue())
                && ResourceVisibilityEnum.SHARED.getValue().equals(doc.getVisibility());
    }
}
