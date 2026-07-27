package com.yzh.aizhikuresourcebackend.service.review;

import com.yzh.aizhikuresourcebackend.domain.entity.User;

/**
 * 统一审核接口
 *
 * @author yzh
 * @since 2026/7/27
 **/
public interface ReviewService {
    /**
     * 填充审核信息
     *
     * @param resource  可审核资源（Picture / Document / Video）
     * @param loginUser 当前操作用户
     */
    void fillReviewInfo(AuditableResource resource, User loginUser);

    /**
     * 判断是否需要进入待审核
     *
     * @param resource  可审核资源（Picture / Document / Video）
     * @param loginUser 当前操作用户
     * @return true 表示需要审核，false 表示不需要审核
     */
    boolean requiresReview(AuditableResource resource, User loginUser);

    /**
     * 自动通过时的审核信息
     *
     * @param resource  可审核资源（Picture / Document / Video）
     * @param loginUser 当前操作用户
     * @return 审核信息
     */
    String resolveAutoPassMessage(AuditableResource resource, User loginUser);

    /**
     * 按空间归属设置默认可见性
     *
     * @param spaceId 空间ID
     * @return 默认可见性
     */
    String resolveDefaultVisibility(Long spaceId);

    /**
     * 校验可见性与空间类型是否匹配
     *
     * @param visibility 可见性
     * @param spaceId 空间ID
     */
    void validateVisibility(String visibility, Long spaceId);

    /**
     * 判断资源是否对游客公开
     *
     * @param resource 可审核资源（Picture / Document / Video）
     * @return boolean 表示是否对游客公开
     */
    boolean isResourcePublic(AuditableResource resource);
}
