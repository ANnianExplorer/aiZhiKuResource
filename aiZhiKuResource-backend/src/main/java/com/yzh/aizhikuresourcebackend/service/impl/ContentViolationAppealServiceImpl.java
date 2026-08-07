package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationAppealAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationAppealQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.AuditResultPushDTO;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.PendingApprovalPushDTO;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationAppeal;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationLog;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.ContentViolationActionEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.ContentViolationAppealStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.ContentViolationAppealVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.mapper.ContentViolationAppealMapper;
import com.yzh.aizhikuresourcebackend.service.ContentViolationAppealService;
import com.yzh.aizhikuresourcebackend.service.ContentViolationLogService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.WechatPushLogService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 违规复核申请服务实现
 *
 * <p>并发与可靠性设计（对齐项目既有模式）：
 * <ul>
 *     <li>提交并发：Redisson 锁（tryLock(0, 10s)）内 check-then-insert + DB 生成列 pendingKey 唯一索引
 *         uk_pending 兜底（对齐 workflow_instance 模式）——双实例竞态/锁窗口期撞唯一键 → DuplicateKeyException 转友好报错</li>
 *     <li>事务：addAppeal / handle 均 @Transactional，业务异常整体回滚</li>
 *     <li>通知：提交 → 系统管理员（pushPendingApproval，首个消费方）；处理 → 申请人（pushAuditResult）。
 *         推送为 @Async 异步 + 失败记 wechat_push_log 表定时重试，不阻塞主流程</li>
 * </ul>
 *
 * @author yzh
 * @since 2026/8/7
 */
@Service
@Slf4j
public class ContentViolationAppealServiceImpl extends ServiceImpl<ContentViolationAppealMapper, ContentViolationAppeal>
        implements ContentViolationAppealService {

    /**
     * 复核申请锁前缀（同资源同一时间只允许一个提交请求进入校验+插入临界区）
     */
    private static final String APPEAL_LOCK_PREFIX = "aiZhiKu:contentViolation:appeal:pending:";

    @Resource
    private ContentViolationLogService contentViolationLogService;

    @Resource
    private UserService userService;

    @Resource
    private ResourceRouter resourceRouter;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private WechatPushLogService wechatPushService;

    /**
     * 提交复核申请
     *
     * <p>校验链（锁内执行，DB 唯一键兜底并发）：targetType 值域 → 违规记录存在（reject_mark 且未恢复）→
     * 申请人 = 资源属主（防替他人申请）→ 同资源无 pending 申请（防重复刷屏）。
     * 提交成功后推送待审批提醒给全部系统管理员。
     *
     * @param request 复核申请请求（targetType / targetId / reason）
     * @param userId 当前登录用户 ID（资源属主）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addAppeal(ContentViolationAppealAddRequest request, Long userId) {
        // 0. 资源类型值域校验（对齐 ResourceTypeEnum，非法类型直接拒）
        ThrowUtils.throwIf(ResourceTypeEnum.getByValue(request.getTargetType()) == null,
                ErrorCode.PARAMS_ERROR, "非法资源类型");

        String lockKey = APPEAL_LOCK_PREFIX + request.getTargetType() + ":" + request.getTargetId();
        RLock lock = redissonClient.getLock(lockKey);
        // 锁外先查资源属主名（推送用；查不到则推送时降级为 null，不阻断）
        User applicant = userService.getById(userId);

        ContentViolationLog violationLog;
        Long appealId;
        try {
            // waitTime=0（不等锁，快速失败）+ leaseTime=10s（持锁上限，兜底防死锁）——对齐 ReviewWorkflowBridge
            if (!lock.tryLock(0, 10, TimeUnit.SECONDS)) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "复核申请提交繁忙，请稍后重试");
            }
            // 1. 按 violationLogId 精确校验违规记录（不按 targetType+targetId 猜"最新一条"——同资源多次违规会匹配错）
            // ⚠️ 局部变量不能叫 log——遮蔽 @Slf4j 的 log 字段会导致 log.info/warn 编译错误
            violationLog = contentViolationLogService.getById(request.getViolationLogId());
            ThrowUtils.throwIf(violationLog == null, ErrorCode.OPERATION_ERROR, "违规日志不存在");
            ThrowUtils.throwIf(!ContentViolationActionEnum.REJECT_MARK.getValue().equals(violationLog.getHandledAction()),
                    ErrorCode.OPERATION_ERROR, "该违规记录非审核不通过处置，无需复核");
            ThrowUtils.throwIf(violationLog.getRestoredAt() != null,
                    ErrorCode.OPERATION_ERROR, "该资源已恢复，无需复核");
            // 日志与请求的资源必须一致（防伪造关联其他资源日志）
            ThrowUtils.throwIf(!Objects.equals(violationLog.getTargetType(), request.getTargetType())
                            || !Objects.equals(violationLog.getTargetId(), request.getTargetId()),
                    ErrorCode.PARAMS_ERROR, "违规日志与资源不匹配");

            // 2. 申请人必须是资源属主
            ThrowUtils.throwIf(!Objects.equals(violationLog.getUserId(), userId),
                    ErrorCode.NO_AUTH_ERROR, "只能为自己的违规资源申请复核");

            // 3. 防重复：同资源存在 pending 申请（锁内复查；DB 唯一键 uk_pending 最终兜底）
            long pendingCount = count(new LambdaQueryWrapper<ContentViolationAppeal>()
                    .eq(ContentViolationAppeal::getTargetType, request.getTargetType())
                    .eq(ContentViolationAppeal::getTargetId, request.getTargetId())
                    .eq(ContentViolationAppeal::getStatus, ContentViolationAppealStatusEnum.PENDING.getValue()));
            ThrowUtils.throwIf(pendingCount > 0, ErrorCode.OPERATION_ERROR, "该资源已有复核申请处理中，请等待管理员处理");

            // 4. 入库
            ContentViolationAppeal appeal = new ContentViolationAppeal();
            appeal.setUserId(userId);
            appeal.setTargetType(request.getTargetType());
            appeal.setTargetId(request.getTargetId());
            appeal.setViolationLogId(request.getViolationLogId());
            appeal.setSpaceId(violationLog.getSpaceId());
            appeal.setReason(request.getReason().trim());
            appeal.setStatus(ContentViolationAppealStatusEnum.PENDING.getValue());
            save(appeal);
            appealId = appeal.getId();

            log.info("[Appeal] 复核申请已提交: userId={}, target={}#{}, reasonLen={}",
                    userId, request.getTargetType(), request.getTargetId(), appeal.getReason().length());
        } catch (DuplicateKeyException e) {
            // ⚠️ 并发兜底：DB 唯一键 uk_pending 冲突（锁窗口期竞态 / 多实例同时提交）→ 转友好报错
            log.warn("[Appeal] 复核申请并发冲突（uk_pending）: target={}#{}, userId={}",
                    request.getTargetType(), request.getTargetId(), userId);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "该资源已有复核申请处理中，请等待管理员处理");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "复核申请提交被中断，请重试");
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }

        // 5. 通知系统管理员（@Async 异步推送，失败记 push_log 表定时重试；管理员列表查询失败不影响申请提交）
        notifyAdminsPendingAppeal(request, appealId, applicant, violationLog);
    }

    /**
     * 提交申请 → 待审批提醒推送给全部系统管理员
     *
     * <p>pushPendingApproval 的接收者语义是"审批人"，复核场景审批人 = 系统管理员（任意管理员均可处理）。
     * workflowInstanceId 字段复用为幂等键（存 appealId）。
     *
     * @param request 复核申请请求（targetType / targetId / reason）
     * @param appealId 复核申请 ID
     * @param applicant 申请人
     * @param violationLog 违规日志
     */
    private void notifyAdminsPendingAppeal(ContentViolationAppealAddRequest request, Long appealId,
                                           User applicant, ContentViolationLog violationLog) {
        try {
            String resourceTitle = resolveResourceTitle(request.getTargetType(), request.getTargetId());
            List<User> admins = userService.lambdaQuery()
                    .eq(User::getUserRole, UserConstant.ADMIN_ROLE)
                    .list();
            if (CollectionUtils.isEmpty(admins)) {
                log.warn("[Appeal] 无系统管理员可通知，跳过待审批推送: appealId={}", appealId);
                return;
            }
            for (User admin : admins) {
                wechatPushService.pushPendingApproval(new PendingApprovalPushDTO()
                        .setReceiverUserId(admin.getId())
                        .setApplicantName(applicant == null ? null : applicant.getUserName())
                        .setResourceTitle(resourceTitle)
                        .setResourceType(request.getTargetType())
                        .setStepName("用户发起内容安全复核申请")
                        .setWorkflowInstanceId(appealId));
            }
            log.info("[Appeal] 待审批推送完成: appealId={}, adminCount={}", appealId, admins.size());
        } catch (Exception e) {
            // 推送失败绝不影响申请提交（异步内部也有降级，这里双保险）
            log.error("[Appeal] 待审批推送异常（不影响提交）: appealId={}", appealId, e);
        }
    }

    /**
     * 用户端：我的复核申请分页（强制只看当前登录用户，userId 由调用方覆盖）
     *
     * @param request 分页请求（userId / targetType / targetId / status / createTime / updateTime）
     * @param userId 当前登录用户 ID（资源属主）
     * @return 分页结果
     */
    @Override
    public Page<ContentViolationAppealVO> myPage(ContentViolationAppealQueryRequest request, Long userId) {
        request.setUserId(userId);
        return adminPage(request);
    }

    /**
     * 构建管理端分页查询条件（Lambda 风格，对齐项目主流写法）
     *
     * <p>排序字段为动态白名单（createTime/updateTime），Lambda 分支避免字符串列名
     * （LambdaQueryWrapper 的 orderBy 仅 SFunction 重载，无法直接传字符串字段）。
     *
     * @param request 分页请求（userId / targetType / targetId / status / createTime / updateTime / sortField / sortOrder）
     * @return 查询条件包装器
     */
    private LambdaQueryWrapper<ContentViolationAppeal> getQueryWrapper(ContentViolationAppealQueryRequest request) {
        LambdaQueryWrapper<ContentViolationAppeal> queryWrapper = new LambdaQueryWrapper<>();

        Long id = request.getId();
        Long userId = request.getUserId();
        String targetType = request.getTargetType();
        Long targetId = request.getTargetId();
        String status = request.getStatus();
        Date startTime = request.getStartTime();
        Date endTime = request.getEndTime();
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();

        // 值域校验：资源类型 / 申请状态
        ThrowUtils.throwIf(StrUtil.isNotBlank(targetType) && ResourceTypeEnum.getByValue(targetType) == null,
                ErrorCode.PARAMS_ERROR, "非法资源类型");
        ThrowUtils.throwIf(StrUtil.isNotBlank(status) && ContentViolationAppealStatusEnum.getByValue(status) == null,
                ErrorCode.PARAMS_ERROR, "非法申请状态");

        queryWrapper.eq(ObjectUtil.isNotEmpty(id), ContentViolationAppeal::getId, id);
        queryWrapper.eq(ObjectUtil.isNotEmpty(userId), ContentViolationAppeal::getUserId, userId);
        queryWrapper.eq(StrUtil.isNotBlank(targetType), ContentViolationAppeal::getTargetType, targetType);
        queryWrapper.eq(ObjectUtil.isNotEmpty(targetId), ContentViolationAppeal::getTargetId, targetId);
        queryWrapper.eq(StrUtil.isNotBlank(status), ContentViolationAppeal::getStatus, status);
        queryWrapper.ge(ObjUtil.isNotEmpty(startTime), ContentViolationAppeal::getCreateTime, startTime);
        queryWrapper.lt(ObjUtil.isNotEmpty(endTime), ContentViolationAppeal::getCreateTime, endTime);

        // 排序（白名单仅 createTime/updateTime，Lambda 分支避免字符串列名）
        if (StrUtil.isNotBlank(sortField)) {
            ThrowUtils.throwIf(
                    !SortFieldsConstant.CONTENT_VIOLATION_APPEAL__ALLOWED_SORT_FIELDS.contains(sortField),
                    ErrorCode.PARAMS_ERROR, "非法排序字段"
            );
            boolean isAsc = "ascend".equals(sortOrder);
            if ("updateTime".equals(sortField)) {
                queryWrapper.orderBy(true, isAsc, ContentViolationAppeal::getUpdateTime);
            } else {
                queryWrapper.orderBy(true, isAsc, ContentViolationAppeal::getCreateTime);
            }
        } else {
            // 兜底 id 降序（新申请优先：管理员处理按提交顺序倒序看）
            queryWrapper.orderByDesc(ContentViolationAppeal::getId);
        }
        return queryWrapper;
    }

    /**
     * 管理端分页查询（新申请优先，VO 填充申请人用户名 + 资源标题/缩略图）
     *
     * @param request 分页请求（userId / targetType / targetId / status / createTime / updateTime / sortField / sortOrder）
     * @return 分页结果
     */
    @Override
    public Page<ContentViolationAppealVO> adminPage(ContentViolationAppealQueryRequest request) {
        LambdaQueryWrapper<ContentViolationAppeal> wrapper = getQueryWrapper(request);
        Page<ContentViolationAppeal> page = page(new Page<>(request.getCurrent(), request.getPageSize()), wrapper);
        Page<ContentViolationAppealVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        List<ContentViolationAppealVO> voList = page.getRecords().stream()
                .map(ContentViolationAppealVO::objToVo)
                .collect(Collectors.toList());
        fillUserNames(voList);
        fillResourceInfo(voList);
        voPage.setRecords(voList);
        return voPage;
    }

    /**
     * 处理复核申请（事务）
     *
     * <p>approve：优先复用违规日志恢复（restore 完整校验 + 回填 restoredBy/restoredAt）；
     * 日志缺失（如已被手动恢复）时兜底直接恢复资源——restoreResource 条件更新（REJECT→PASS）幂等。
     * 处理后推送结果给申请人（@Async 异步，失败记 push_log 表）。
     *
     * @param appealId 复核申请 ID
     * @param action 处理动作（approve / reject）
     * @param remark 处理备注（驳回原因回显给申请人，approve 可为空）
     * @param adminUserId 管理员 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handle(Long appealId, String action, String remark, Long adminUserId) {
        ContentViolationAppeal appeal = getById(appealId);
        ThrowUtils.throwIf(appeal == null, ErrorCode.NOT_FOUND_ERROR, "复核申请不存在");
        ThrowUtils.throwIf(!ContentViolationAppealStatusEnum.PENDING.getValue().equals(appeal.getStatus()),
                ErrorCode.OPERATION_ERROR, "该申请已处理过，请勿重复处理");

        // ⚠️ 动作值（approve/reject）≠ 状态值（approved/rejected）——必须动作→状态显式映射，
        // 直接用 getByValue(action) 会因 'approve' ≠ 'approved' 匹配不到而误报"非法处理动作"（2026-08-07 线上报错修复）
        ContentViolationAppealStatusEnum statusEnum = switch (action) {
            case "approve" -> ContentViolationAppealStatusEnum.APPROVED;
            case "reject" -> ContentViolationAppealStatusEnum.REJECTED;
            default -> throw new BusinessException(ErrorCode.PARAMS_ERROR, "非法处理动作（approve / reject）");
        };

        if (statusEnum == ContentViolationAppealStatusEnum.APPROVED) {
            // 按申请关联的违规日志精确恢复（violationLogId）；日志缺失或已被手动恢复 → 兜底直接恢复资源（条件更新幂等）
            ContentViolationLog violationLog = contentViolationLogService.getById(appeal.getViolationLogId());
            if (violationLog != null && violationLog.getRestoredAt() == null) {
                contentViolationLogService.restore(violationLog.getId(), adminUserId);
            } else {
                log.warn("[Appeal] 违规日志缺失或已恢复（可能管理员已手动处理），兜底直接恢复资源: violationLogId={}, target={}#{}",
                        appeal.getViolationLogId(), appeal.getTargetType(), appeal.getTargetId());
                resourceRouter.restoreResource(appeal.getTargetType(), appeal.getTargetId());
            }
        }

        // 更新申请状态 + 处理人/时间/备注
        ContentViolationAppeal update = new ContentViolationAppeal();
        update.setId(appealId);
        update.setStatus(statusEnum.getValue());
        update.setHandledBy(adminUserId);
        update.setHandledAt(new Date());
        update.setRemark(StrUtil.isBlank(remark) ? null : StrUtil.sub(remark.trim(), 0, 500));
        updateById(update);

        log.info("[Appeal] 复核申请已处理: appealId={}, action={}, admin={}, target={}#{}",
                appealId, action, adminUserId, appeal.getTargetType(), appeal.getTargetId());

        // 处理结果推送申请人（异步；推送失败不影响处理结果落库）
        notifyApplicantResult(appeal, statusEnum);
    }

    /**
     * 处理完成 → 审核结果推送申请人（approved=true 已恢复 / approved=false 驳回 + 原因）
     *
     * <p>workflowInstanceId 字段复用为幂等键（存 appealId），与审核工作流共用一条推送链路。
     *
     * @param appeal 申请实体
     * @param statusEnum 处理结果枚举（approved / rejected）
     */
    private void notifyApplicantResult(ContentViolationAppeal appeal, ContentViolationAppealStatusEnum statusEnum) {
        try {
            boolean approved = statusEnum == ContentViolationAppealStatusEnum.APPROVED;
            wechatPushService.pushAuditResult(new AuditResultPushDTO()
                    .setReceiverUserId(appeal.getUserId())
                    .setResourceTitle(resolveResourceTitle(appeal.getTargetType(), appeal.getTargetId()))
                    .setResourceType(appeal.getTargetType())
                    .setResourceId(appeal.getTargetId())
                    .setApproved(approved)
                    .setRejectReason(approved ? null : StrUtil.blankToDefault(appeal.getRemark(), "经人工复核，维持违规判定"))
                    .setWorkflowInstanceId(appeal.getId()));
        } catch (Exception e) {
            // 推送失败绝不影响处理结果（异步内部也有降级，这里双保险）
            log.error("[Appeal] 处理结果推送异常（不影响处理）: appealId={}", appeal.getId(), e);
        }
    }

    /**
     * 解析资源标题（复用 ResourceRouter.getResourceInfo；查不到时降级为通用文案）
     *
     * @param targetType 资源类型
     * @param targetId 资源 ID
     * @return 资源标题（查不到时返回"内容安全违规资源"）
     */
    private String resolveResourceTitle(String targetType, Long targetId) {
        try {
            ResourceInfo info = resourceRouter.getResourceInfo(targetType, targetId);
            if (info != null && StrUtil.isNotBlank(info.getTitle())) {
                return info.getTitle();
            }
        } catch (Exception e) {
            log.warn("[Appeal] 资源标题解析失败，使用降级文案: target={}#{}", targetType, targetId);
        }
        return "内容安全违规资源";
    }

    /**
     * 批量填充申请人用户名（IN 查询 user 表，避免 N+1）
     *
     * @param voList VO 列表
     */
    private void fillUserNames(List<ContentViolationAppealVO> voList) {
        if (CollectionUtils.isEmpty(voList)) {
            return;
        }
        Set<Long> userIds = voList.stream()
                .map(ContentViolationAppealVO::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return;
        }
        Map<Long, String> nameMap = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getUserName));
        voList.forEach(vo -> vo.setUserName(nameMap.get(vo.getUserId())));
    }

    /**
     * 批量填充资源标题/缩略图（复用 ResourceRouter.getResourceInfo，与违规日志页一致）
     *
     * @param voList VO 列表
     */
    private void fillResourceInfo(List<ContentViolationAppealVO> voList) {
        if (CollectionUtils.isEmpty(voList)) {
            return;
        }
        voList.forEach(vo -> {
            if (vo.getTargetType() == null || vo.getTargetId() == null) {
                return;
            }
            ResourceInfo info = resourceRouter.getResourceInfo(vo.getTargetType(), vo.getTargetId());
            if (info != null) {
                vo.setResourceTitle(info.getTitle());
                vo.setResourceThumbnail(info.getThumbnail());
            }
        });
    }
}
