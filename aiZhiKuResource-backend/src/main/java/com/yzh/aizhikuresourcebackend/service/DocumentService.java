package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.document.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Document;
import com.yzh.aizhikuresourcebackend.domain.vo.document.DocumentVO;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmission;
import org.springframework.web.multipart.MultipartFile;

/**
* @author yzh
* @description 针对表【document(文档资源表)】的数据库操作Service
* @createDate 2026-07-07 17:46:17
*/
public interface DocumentService extends IService<Document> {

    /**
     * 上传文档
     *
     * @param file       文件
     * @param request    上传请求
     * @param userId     用户id
     * @param admission  上传额度准入凭证（controller 已预占；传 null 视为不限制）
     * @return 文档信息
     */
    DocumentVO uploadDocument(MultipartFile file, DocumentUploadRequest request, Long userId,
                              UploadAdmission admission);

    /**
     * 编辑文档
     *
     * @param request    编辑请求
     * @param userId     用户id
     * @param clientIp   可信客户端 IP（编辑转公开时参与频控）
     */
    void editDocument(DocumentEditRequest request, Long userId, String clientIp);

    /**
     * 更新文档信息
     *
     * @param request    更新请求
     * @param adminId    管理员id
     */
    void updateDocument(DocumentUpdateRequest request, Long adminId);

    /**
     * 获取文档信息
     *
     * @param document 文档实体
     * @param userId   用户id
     * @return 文档信息
     */
    DocumentVO getDocumentVO(Document document, Long userId);

    /**
     * 获取公开文档信息
     *
     * @param request    查询请求
     * @return 文档信息
     */
    Page<DocumentVO> listPublicDocumentVoByPage(DocumentQueryRequest request);

    /**
     * 获取文档列表
     *
     * @param request    查询请求
     * @return 文档列表
     */
    Page<Document>   listDocumentByPage(DocumentQueryRequest request);

    /**
     * 删除文档
     *
     * @param id     文档id
     * @param userId 用户id
     */
    void deleteDocument(Long id, Long userId);

    /**
     * 文档审核
     *
     * @param request    审核请求
     * @param adminId    管理员id
     */
    void doDocumentReview(DocumentReviewRequest request, Long adminId);

    /**
     * 分享文档审核结果
     * @param documentId 文档ID
     * @param approved 审核结果
     * @param prevVisibility 上一次的文档可见性
     */
    void onShareAuditResult(Long documentId, boolean approved, String prevVisibility);

    /**
     * 取消 / 撤销 分享
     * @param bizId 业务id
     * @param prevVisibility 上一次的文档可见性
     */
    void onShareCancelled(Long bizId, String prevVisibility);
}
