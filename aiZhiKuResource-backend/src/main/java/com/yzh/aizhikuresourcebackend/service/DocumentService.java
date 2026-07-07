package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.document.DocumentEditRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.document.DocumentQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.document.DocumentUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.document.DocumentUploadRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.PictureReviewRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Document;
import com.yzh.aizhikuresourcebackend.domain.vo.document.DocumentVO;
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
     * @return 文档信息
     */
    DocumentVO uploadDocument(MultipartFile file, DocumentUploadRequest request, Long userId);

    /**
     * 编辑文档
     *
     * @param request    编辑请求
     * @param userId     用户id
     */
    void editDocument(DocumentEditRequest request, Long userId);

    /**
     * 更新文档信息
     *
     * @param request    更新请求
     */
    void updateDocument(DocumentUpdateRequest request);

    /**
     * 获取文档信息
     *
     * @param id     文档id
     * @param userId 用户id
     * @return 文档信息
     */
    DocumentVO getDocumentVO(Long id, Long userId);

    /**
     * 获取公开文档信息
     *
     * @param request    查询请求
     * @return 文档信息
     */
    Page<DocumentVO> listPublicDocumentVoByPage(DocumentQueryRequest request);

    /**
     * 获取我的文档信息
     *
     * @param request    查询请求
     * @param userId     用户id
     * @return 文档信息
     */
    Page<DocumentVO> listMyDocumentVoByPage(DocumentQueryRequest request, Long userId);

    /**
     * 获取空间文档信息
     *
     * @param request    查询请求
     * @param userId     用户id
     * @return 文档信息
     */
    Page<DocumentVO> listSpaceDocumentVoByPage(DocumentQueryRequest request, Long userId);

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
     * 删除文档（管理员）
     *
     * @param id     文档id
     */
    void deleteDocumentByAdmin(Long id);

    /**
     * 文档审核
     *
     * @param request    审核请求
     * @param adminId    管理员id
     */
    void doDocumentReview(PictureReviewRequest request, Long adminId);

    /**
     * 申请分享
     *
     * @param documentId 文档id
     * @param userId     用户id
     * @return 分享实例id
     */
    Long applyShare(Long documentId, Long userId);

    /**
     * 分享审核结果
     *
     * @param documentId 文档id
     * @param approved    是否通过
     * @param instanceId  分享实例id
     */
    void onShareAuditResult(Long documentId, boolean approved, Long instanceId);

}
