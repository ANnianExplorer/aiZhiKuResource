package com.yzh.aizhikuresourcebackend.manager.upload.document;

import cn.hutool.core.util.StrUtil;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.domain.entity.Document;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.service.DocumentService;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Objects;

/**
 * 文档预览服务
 * ⚠️ 前置依赖：CosManager.generatePresignedUrl / generateDocPreviewUrl（见 §17.2）
 *
 * @author yzh
 * @since 2026/7/7
 }
 */
@Service
@Slf4j
public class DocumentPreviewService {

    @Resource
    private CosManager cosManager;

    @Resource
    private DocumentService documentService;

    @Resource
    private FileAccessService fileAccessService;

    @Resource
    private SpaceService spaceService;

    /**
     * 生成文档预览 URL
     * 统一策略：公开文档 → CDN；私有文档 → 预签名 URL（30 分钟）；Office → COS 文档预览
     * ⚠️ 严禁直接返回裸 COS URL，否则私有文档链接永久泄露、绕过权限校验
     */
    public String generatePreviewUrl(Long documentId, Long userId) {
        // 1. 校验文档存在性
        ThrowUtils.throwIf(documentId == null, ErrorCode.PARAMS_ERROR);
        Document document = documentService.getById(documentId);
        ThrowUtils.throwIf(document == null, ErrorCode.NOT_FOUND_ERROR, "文档不存在");

        // 2. 判断文档是否为公开资源
        boolean isPublic = isDocumentPublic(document);
        if (!isPublic) {
            ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");
            // 3. 校验用户是否有权限访问文档（私有文档）
            // TODO: 2026/7/7 还要校验空间权限 =====> 这里可以结合 sa-token 的角色权限
            boolean isOwner = Objects.equals(document.getUserId(), userId);
            boolean isSpaceMember = document.getSpaceId() != null
                    && spaceService.isSpaceMember(document.getSpaceId(), userId);
            ThrowUtils.throwIf(!isOwner && !isSpaceMember,
                    ErrorCode.NO_AUTH_ERROR, "无权访问该文档");
        }
        // 4. 生成预览 URL
        String cosKey = fileAccessService.toCosKey(document.getUrl());
        String suffix = StrUtil.blankToDefault(document.getFileFormat(), "").toLowerCase();

        // 5. 预览方式区分
        // 5.1 公开文档，走 CDN 直链（无需预签名）
        if (isPublic) {
            return fileAccessService.getAccessUrl(cosKey, true);
        }
        // 5.2 私有文档，走 COS 文档预览（30 分钟有效） 预签名 URL
        if (FileConstant.OFFICE_TYPE_LIST.contains(suffix)) {
            return cosManager.generateDocPreviewUrl(cosKey);
        }
        return cosManager.generatePresignedUrl(cosKey, Duration.ofMinutes(30));
    }



    /**
     * 判断文档是否为公开资源
     * 抽出独立方法便于 Service 层复用，避免"应该在实体上定义 isPublic 但又不想污染实体"的取舍
     */
    public static boolean isDocumentPublic(Document doc) {
        if (doc == null) return false;
        return Objects.equals(doc.getReviewStatus(), 1)
                && "shared".equals(doc.getVisibility())
                && doc.getSpaceId() == null;
    }
}