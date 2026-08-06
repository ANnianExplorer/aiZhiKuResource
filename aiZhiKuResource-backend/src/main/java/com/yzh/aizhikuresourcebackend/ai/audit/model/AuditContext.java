package com.yzh.aizhikuresourcebackend.ai.audit.model;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 审核上下文：一次审核任务入参
 *
 * @author yzh
 * @since 2026/8/5
 */
@Data
public class AuditContext implements Serializable {

    private String bizType;

    private Long bizId;

    private Long spaceId;

    private Long userId;

    private String auditPhase;

    /**
     * 资源访问 URL（图片/视频封面/文档封面）
     */
    private String resourceUrl;

    private String title;

    private String description;

    private String categoryName;

    private List<String> tags;


    private List<String> extraFrameUrls;  // 视频关键帧 URL 列表，非视频时为 null

    private static final long serialVersionUID = 1L;
}