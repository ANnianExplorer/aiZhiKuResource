package com.yzh.aizhikuresourcebackend.service.review.impl;

import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceTypeEnum;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.review.AuditableResource;
import com.yzh.aizhikuresourcebackend.service.review.ReviewService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.Objects;

/**
 * 统一审核判定服务
 * 替代 PictureServiceImpl / DocumentServiceImpl / VideoServiceImpl 中的
 * fillReviewInfo / requiresXxxReview / resolveDefaultVisibility / validateVisibility / resolveAutoPassMessage
 *
 * @author yzh
 * @since 2026/7/27
 */
@Service
@Slf4j
public class ReviewServiceImpl implements ReviewService {

    @Resource
    private UserService userService;
    @Resource
    private SpaceService spaceService;

    /**
     * AI 系统用户 ID（seed_ai_system_user.sql；ResourceRouter.rejectResource 同源标记违规资源）
     */
    private static final long AI_SYSTEM_USER_ID = 1L;

    // ═══════════════════ 审核判定 ═══════════════════

    /**
     * 填充审核信息（统一入口，替换三个 Service 各自的 fillReviewInfo）
     *
     * @param resource  可审核资源（Picture / Document / Video）
     * @param loginUser 当前操作用户
     */
    @Override
    public void fillReviewInfo(AuditableResource resource, User loginUser) {
        fillReviewInfo(resource, loginUser, null);
    }

    /**
     * 填充审核信息（编辑场景）
     *
     * @param resource       可审核资源（编辑后的快照，visibility 已变更）
     * @param loginUser      当前操作用户
     * @param prevVisibility 编辑前的可见性
     */
    @Override
    public void fillReviewInfo(AuditableResource resource, User loginUser, String prevVisibility) {
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");

        // ⚠️ 2026-08-07 安全加固：AI 内容安全违规标记（ResourceRouter.rejectResource：reviewerId=AI 系统用户 1L）
        // 的资源**禁止申请共享审批**——否则人工 approve 会把违规资源复活公开（REJECT → PASS + shared），
        // 绕过 AI 违规判定。判定口径：
        //   - reviewStatus=REJECT && reviewerId=AI 系统用户 → AI 违规标记（人工拒绝的 reviewerId 是管理员，不拦）
        //   - visibility=shared → 正在申请共享（改元数据/改回私有不拦）
        // 管理员在违规日志页"恢复"后（REJECT→PASS，reviewerId 清空）自然放行，可重新申请。
        if (Objects.equals(resource.getReviewStatus(), ReviewStatusEnum.REJECT.getValue())
                && Objects.equals(resource.getReviewerId(), AI_SYSTEM_USER_ID)
                && ResourceVisibilityEnum.SHARED.getValue().equals(resource.getVisibility())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "资源因内容安全审核未通过，无法申请共享，请联系管理员处理");
        }

        // 编辑场景：用 requiresReviewOnEdit 避免已审核通过的资源被重新打回 REVIEWING
        boolean needReview;
        if (prevVisibility != null) {
            needReview = requiresReviewOnEdit(resource, prevVisibility, loginUser);
        } else {
            needReview = requiresReview(resource, loginUser);
        }

        if (needReview) {
            resource.setReviewStatus(ReviewStatusEnum.REVIEWING.getValue());
            // 注意：不在此处创建工作流实例。
            // 工作流创建由 ReviewWorkflowBridge 在事务提交后触发（见 §3.3）
            return;
        }
        // 自动通过
        resource.setReviewStatus(ReviewStatusEnum.PASS.getValue());
        resource.setReviewerId(loginUser.getId());
        resource.setReviewTime(new Date());
        resource.setReviewMessage(resolveAutoPassMessage(resource, loginUser));
        if (resource.getPublishTime() == null) {
            resource.setPublishTime(new Date());
        }
    }

    /**
     * 判断是否需要进入待审核
     * 1、公共空间：管理员自动过，普通用户需审
     * 2、私人空间：自动通过，但是 仅「对外公开 SHARED」需审核
     * 3、团队空间：自动通过，仅「团队可见 SHARED」需审核
     *
     * @param resource  可审核资源（Picture / Document / Video）
     * @param loginUser 当前操作用户
     * @return true 表示需要审核，false 表示不需要审核
     */
    @Override
    public boolean requiresReview(AuditableResource resource, User loginUser) {
        Long spaceId = resource.getSpaceId();

        // 公共库：管理员自动过，普通用户需审
        if (spaceId == null) {
            return !userService.isAdmin(loginUser);
        }
        // 仅「对外公开 SHARED」需审核；TEAM / PRIVATE 仅空间内可见
        if (!ResourceVisibilityEnum.SHARED.getValue().equals(resource.getVisibility())) {
            return false;
        }
        // 私有空间或团队空间 + SHARED → 都需要审核
        return true;
    }

    /**
     * 判断编辑时是否需要触发重新审核（比 requiresReview 更精确，考虑可见性变更）
     *
     * @param resource       编辑后的资源快照
     * @param prevVisibility 编辑前的可见性
     * @param loginUser      当前用户
     * @return true=需要审核，false=自动通过
     */
    public boolean requiresReviewOnEdit(AuditableResource resource, String prevVisibility, User loginUser) {
        // 可见性没变成 shared → 不需要审核
        if (!ResourceVisibilityEnum.SHARED.getValue().equals(resource.getVisibility())) {
            return false;
        }
        // 原来就是 shared 且已审核通过 → 编辑元信息不触发重新审核
        if (ResourceVisibilityEnum.SHARED.getValue().equals(prevVisibility)
                && Objects.equals(resource.getReviewStatus(), ReviewStatusEnum.PASS.getValue())) {
            return false;
        }
        return requiresReview(resource, loginUser);
    }

    /**
     * 自动通过时的审核信息
     * @param resource  可审核资源（Picture / Document / Video）
     * @param loginUser 当前操作用户
     * @return 审核信息
     */
    @Override
    public String resolveAutoPassMessage(AuditableResource resource, User loginUser) {
        Long spaceId = resource.getSpaceId();
        if (spaceId == null) {
            return "管理员上传自动通过";
        }
        Space space = spaceService.getById(spaceId);
        if (space != null && Objects.equals(space.getSpaceType(), SpaceTypeEnum.TEAM.getValue())) {
            if (ResourceVisibilityEnum.TEAM.getValue().equals(resource.getVisibility())) {
                return "团队空间内可见，自动通过";
            }
        }
        if (ResourceVisibilityEnum.PRIVATE.getValue().equals(resource.getVisibility())) {
            return "空间内私有可见，自动通过";
        }
        return "自动通过";
    }
    // ═══════════════════ 可见性 ═══════════════════

    /**
     * 按空间归属设置默认可见性
     * @param spaceId 空间ID
     * @return 默认可见性
     */
    @Override
    public String resolveDefaultVisibility(Long spaceId) {
        if (spaceId == null) {
            return ResourceVisibilityEnum.SHARED.getValue();
        }
        Space space = spaceService.getById(spaceId);
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        if (Objects.equals(space.getSpaceType(), SpaceTypeEnum.TEAM.getValue())) {
            return ResourceVisibilityEnum.TEAM.getValue();
        }
        return ResourceVisibilityEnum.PRIVATE.getValue();
    }

    /**
     * 校验可见性与空间类型是否匹配
     * @param visibility 可见性
     * @param spaceId 空间ID
     */
    @Override
    public void validateVisibility(String visibility, Long spaceId) {
        if (spaceId == null) {
            ThrowUtils.throwIf(
                    !ResourceVisibilityEnum.SHARED.getValue().equals(visibility),
                    ErrorCode.PARAMS_ERROR, "公共库资源仅支持公开分享");
            return;
        }
        Space space = spaceService.getById(spaceId);
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        if (Objects.equals(space.getSpaceType(), SpaceTypeEnum.PRIVATE.getValue())) {
            ThrowUtils.throwIf(
                    ResourceVisibilityEnum.TEAM.getValue().equals(visibility),
                    ErrorCode.PARAMS_ERROR, "私密空间不支持团队可见");
        }
    }

    /**
     * 判断资源是否对游客公开
     * @param resource 可审核资源（Picture / Document / Video）
     * @return boolean 表示是否对游客公开
     */
    @Override
    public boolean isResourcePublic(AuditableResource resource) {
        if (resource == null) return false;
        if (!Objects.equals(resource.getReviewStatus(), ReviewStatusEnum.PASS.getValue())) {
            return false;
        }
        if (resource.getVisibility() == null) {
            return resource.getSpaceId() == null; // 存量兼容
        }
        return ResourceVisibilityEnum.SHARED.getValue().equals(resource.getVisibility());
    }
}