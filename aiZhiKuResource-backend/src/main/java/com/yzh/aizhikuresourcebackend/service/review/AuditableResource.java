package com.yzh.aizhikuresourcebackend.service.review;

import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;

import java.util.Date;

/**
 * 可审核资源接口 — Picture / Document / Video 实体实现此接口
 * 使得 ReviewService 可以用一套代码处理三种资源类型
 *
 * @author yzh
 * @since 2026/7/27
 */
public interface AuditableResource {

    // ═══════════════════ 资源基础信息 ═══════════════════

    /** 资源类型（PICTURE / DOCUMENT / VIDEO） */
    ResourceTypeEnum getTargetType();

    /** 资源 ID */
    Long getTargetId();

    /** 资源标题/名称 */
    String getTitle();

    /** 上传者/所有者 ID */
    Long getUserId();

    /** 所属空间 ID（null = 公共库） */
    Long getSpaceId();

    // ═══════════════════ 可见性 ═══════════════════

    /** 可见性（private / team / shared） */
    String getVisibility();
    void setVisibility(String visibility);

    // ═══════════════════ 审核相关 ═══════════════════

    /** 审核状态：0=待审核 1=通过 2=拒绝 */
    Integer getReviewStatus();
    void setReviewStatus(Integer status);

    /** 审核信息 */
    String getReviewMessage();
    void setReviewMessage(String message);

    /** 审核人 ID */
    Long getReviewerId();
    void setReviewerId(Long reviewerId);

    /** 审核时间 */
    Date getReviewTime();
    void setReviewTime(Date reviewTime);

    // ═══════════════════ 发布 ═══════════════════

    /** 发布时间（审核通过后的公开时间） */
    Date getPublishTime();
    void setPublishTime(Date publishTime);

}