package com.yzh.aizhikuresourcebackend.manager.upload;

import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 上传请求记录（领域对象，与 resource_admission_request 表对应）。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Data
@Builder
public class UploadRequestRecord {

    private Long id;
    private long attempt;
    private Boolean sharedSubmission;

    private Long userId;

    private String requestId;

    private String resourceType;

    private UploadOperationEnum operation;

    private Long targetId;

    private Long spaceId;

    private String fingerprint;

    /** RESERVED / SETTLED / RELEASED。 */
    private String status;

    private long reservedBytes;

    private long actualBytes;

    private Long resourceId;

    /** COS 对象 key（用于超时预占重试时清理孤儿对象）。 */
    private String objectKey;

    /** 预占时固定的北京自然日。 */
    private LocalDate usageDate;

    private boolean userCountReserved;

    private boolean siteBytesReserved;

    private boolean siteCountReserved;

    private LocalDateTime updatedAt;
}
