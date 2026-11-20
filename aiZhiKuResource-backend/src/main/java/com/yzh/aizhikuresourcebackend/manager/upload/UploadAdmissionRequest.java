package com.yzh.aizhikuresourcebackend.manager.upload;

import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import lombok.Builder;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

/**
 * 上传准入请求：Controller 完成鉴权后组装。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Data
@Builder
public class UploadAdmissionRequest {

    private Long userId;

    /** 管理员不扣个人日份数，但仍受全站字节/频控约束。 */
    private boolean admin;

    /** 前端一次操作一个；为空时服务端生成（仅能保证本次幂等）。 */
    private String requestId;

    /** picture / document / video。 */
    private String resourceType;

    private UploadOperationEnum operation;

    /** 替换/编辑的目标资源 ID。 */
    private Long targetId;

    private Long spaceId;

    /** 文件上传时的原始 MultipartFile。 */
    private MultipartFile file;

    /** URL 导入时的文件名（用于扩展名校验）。 */
    private String fileName;

    /** 文件大小；URL 导入为 0（按单张上限预占）。 */
    private long declaredBytes;

    /** URL / 批量项的指纹来源（通常是 URL 字符串）。 */
    private String fingerprintSource;

    /** 本次投稿会进入 shared（需要全站公开申请额度，仅文档/视频）。 */
    private boolean sharedSubmission;

    /** 可信客户端 IP（由 UploadClientIpResolver 解析）。 */
    private String clientIp;
}
