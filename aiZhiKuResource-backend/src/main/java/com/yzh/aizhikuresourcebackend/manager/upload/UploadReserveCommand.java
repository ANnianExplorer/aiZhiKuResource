package com.yzh.aizhikuresourcebackend.manager.upload;

import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

/**
 * 事务预占命令：一次性描述“扣哪些维度、上限是多少”。
 *
 * <p>存储实现必须在同一事务内完成“检查 + 累加”，避免先查后写竞态。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Data
@Builder
public class UploadReserveCommand {

    private Long userId;
    private boolean sharedSubmission;

    private String requestId;

    private String resourceType;

    private UploadOperationEnum operation;

    private Long targetId;

    private Long spaceId;

    private String fingerprint;

    private long reservedBytes;

    private LocalDate usageDate;

    /** 是否扣个人日份数（管理员为 false）。 */
    private boolean userCountUsage;

    private long userCountLimit;

    /** 是否扣全站字节（URL 导入按单张上限预占）。 */
    private boolean siteBytesUsage;

    private long siteBytesLimit;

    /** 是否扣全站公开申请数（文档/视频转公开）。 */
    private boolean siteCountUsage;

    private long siteCountLimit;
}
