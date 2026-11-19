package com.yzh.aizhikuresourcebackend.service.review;

import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;

import java.util.Objects;

/**
 * 统一审核接口
 *
 * @author yzh
 * @since 2026/7/27
 **/
public interface ReviewService {
    /**
     * 填充审核信息（上传场景，无 prevVisibility）
     *
     * @param resource  可审核资源（Picture / Document / Video）
     * @param loginUser 当前操作用户
     */
    void fillReviewInfo(AuditableResource resource, User loginUser);

    /**
     * 填充审核信息（编辑场景，传 prevVisibility 避免已审核通过的资源被重新打回 REVIEWING）
     *
     * @param resource       可审核资源（编辑后的快照，visibility 已变更）
     * @param loginUser      当前操作用户
     * @param prevVisibility 编辑前的可见性（captured before visibility change）
     */
    void fillReviewInfo(AuditableResource resource, User loginUser, String prevVisibility);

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

    /**
     * 根据数据库投影判断资源是否公开，兼容公共库中尚未回填可见性的存量资源。
     */
    static boolean isResourcePublic(Integer reviewStatus, String visibility, Long spaceId) {
        if (!Objects.equals(reviewStatus, ReviewStatusEnum.PASS.getValue())) {
            return false;
        }
        return visibility == null ? spaceId == null
                : ResourceVisibilityEnum.SHARED.getValue().equals(visibility);
    }
}
