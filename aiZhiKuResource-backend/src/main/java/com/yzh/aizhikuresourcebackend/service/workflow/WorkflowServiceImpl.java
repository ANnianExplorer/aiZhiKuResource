package com.yzh.aizhikuresourcebackend.service.workflow;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.yzh.aizhikuresourcebackend.domain.entity.*;
import com.yzh.aizhikuresourcebackend.domain.enums.*;
import com.yzh.aizhikuresourcebackend.domain.event.WorkflowCancelledEvent;
import com.yzh.aizhikuresourcebackend.domain.event.WorkflowCompleteEvent;
import com.yzh.aizhikuresourcebackend.domain.event.WorkflowNotifyEvent;
import com.yzh.aizhikuresourcebackend.domain.event.WorkflowStepAdvancedEvent;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.mapper.ResourceSpaceApplyMapper;
import com.yzh.aizhikuresourcebackend.mapper.SpaceUserMapper;
import com.yzh.aizhikuresourcebackend.mapper.WorkflowApprovalMapper;
import com.yzh.aizhikuresourcebackend.mapper.WorkflowInstanceMapper;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.WorkflowDefinitionService;
import com.yzh.aizhikuresourcebackend.service.WorkflowService;
import com.yzh.aizhikuresourcebackend.service.review.AuditableResource;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 工作流服务类
 *
 * @author yzh
 * @since 2026/7/27 14:43:16
 */
@Service
@Slf4j
public class WorkflowServiceImpl implements WorkflowService {
    @Resource
    private WorkflowDefinitionService definitionService;
    @Resource
    private WorkflowInstanceMapper instanceMapper;
    @Resource
    private WorkflowApprovalMapper approvalMapper;
    @Resource
    private ResourceSpaceApplyMapper resourceSpaceApplyMapper;
    @Resource
    private ApplicationEventPublisher eventPublisher;
    @Resource
    private UserService userService;
    @Resource
    private SpaceUserMapper spaceUserMapper;
    @Resource
    private SpaceService spaceService;
    @Resource
    private ResourceRouter resourceRouter;

    /**
     * MySQL 8.0 的 FOR UPDATE NOWAIT 行锁冲突错误码（ER_LOCK_NOWAIT）。
     * 运行时只能按它区分冲突：SQLState 是通用 HY000（海量错误共用），
     * 消息文本与 1205 完全相同（"Lock wait timeout exceeded; try restarting transaction"），
     * 且 Spring 的 MySQL 错误码表只收录 1205/1213，3572 会退化为 UncategorizedSQLException，
     * 故唯一可靠的判别维度就是错误码本身（见 approve() 的 catch 块）。
     */
    private static final int MYSQL_ERRNO_LOCK_NOWAIT = 3572;

    // Caffeine 缓存：工作流定义（极少变化，见 §9.4）
    private final Cache<String, WorkflowDefinition> definitionCache = Caffeine.newBuilder()
            .maximumSize(20)
            .expireAfterWrite(24, TimeUnit.HOURS)
            .build();

    // ═══════════════════ 启动工作流 ═══════════════════

    /**
     * 启动审核工作流
     *
     * @param bizType     picture / document / video
     * @param bizId       资源 ID
     * @param applicantId 申请人 ID
     * @param spaceId     所属空间 ID（null = 公共库）
     * @return 工作流实例
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public WorkflowInstance startAudit(String bizType, Long bizId, Long applicantId, Long spaceId, String prevVisibility) {
        // 0. 参数校验
        if (bizType == null || bizId == null || applicantId == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "启动工作流失败，参数不完整");
        }
        boolean resourceValid = resourceRouter.isResourceValid(bizType, bizId);
        ThrowUtils.throwIf(!resourceValid, ErrorCode.PARAMS_ERROR, "启动工作流失败，资源不存在或已删除");

        LambdaQueryWrapper<User> userQueryWrapper = new LambdaQueryWrapper<User>()
                .eq(User::getId, applicantId)
                .ne(User::getUserRole, UserEnums.BAN.getValue())
                .last("LIMIT 1");
        User user = userService.getOne(userQueryWrapper);
        ThrowUtils.throwIf(user == null, ErrorCode.PARAMS_ERROR, "启动工作流失败，用户不合法");

        // 1. 根据空间类型选择工作流定义
        log.info("startAudit 入参: bizType={}, bizId={}, spaceId={}, prevVisibility={}", bizType, bizId, spaceId, prevVisibility);
        String workflowType = definitionService.resolveWorkflowTypeBySpace(spaceId);
        log.info("resolveWorkflowTypeBySpace 结果: spaceId={}, workflowType={}", spaceId, workflowType);

        // 2. 数据库校验 工作流定义是否启用存在
        WorkflowDefinition workflowDefinition = definitionService.getByType(workflowType);
        ThrowUtils.throwIf(workflowDefinition == null, ErrorCode.PARAMS_ERROR, "启动工作流失败，工作流定义不存在或已禁用");

        // 3. 创建工作流实例
        WorkflowInstance instance = new WorkflowInstance();
        instance.setDefinitionId(workflowDefinition.getId());
        instance.setBizType(bizType);
        instance.setBizId(bizId);
        instance.setApplicantId(applicantId);
        instance.setSpaceId(spaceId);
        instance.setStatus(WorkFlowInstanceStatusEnum.PENDING.getValue());
        instance.setPrevVisibility(prevVisibility);
        instance.setCurrentStep(1);

        // 4. 插入工作流实例
        // 如果触发 DB 的兜底唯一性校验，则会抛出 DuplicateKeyException，返回 存在的 工作流实例
        try {
            int insert = instanceMapper.insert(instance);
        } catch (DuplicateKeyException e) {
            WorkflowInstance existing = instanceMapper.selectOne(
                    new LambdaQueryWrapper<WorkflowInstance>()
                            .eq(WorkflowInstance::getBizType, bizType)
                            .eq(WorkflowInstance::getBizId, bizId)
                            .eq(WorkflowInstance::getStatus, WorkFlowInstanceStatusEnum.PENDING.getValue())
            );
            log.info("工作流实例已存在，复用: bizType={}, bizId={}, instanceId={}", bizType, bizId, existing.getId());
            return existing;
        }

        // 5. 通知 第一步 审批人
        List<WorkflowStep> steps = definitionService.parseSteps(workflowDefinition);
        ThrowUtils.throwIf(steps.isEmpty(), ErrorCode.PARAMS_ERROR, "工作流定义配置错误，步骤为空");
        publishNotifyEvent(instance, steps.get(0));
        log.info("审核工作流启动: type={}, bizType={}, bizId={}, instanceId={}",
                workflowType, bizType, bizId, instance.getId());

        // 6. 返回工作流实例
        return instance;
    }
    // ═══════════════════ 审批操作 ═══════════════════

    /**
     * 执行审批（通过 / 拒绝）
     * -
     * 并发安全：SELECT FOR UPDATE NOWAIT（悲观锁）
     * 幂等安全：同一审批人对同一步骤重复请求 → 抛业务异常
     * 锁冲突翻译：NOWAIT 冲突(3572)/等锁超时(1205)/死锁(1213) → "该审批正在处理中"业务异常，
     * 避免并发点击时裸抛"系统错误"（MySQL 3572 的 SQLState=HY000，Spring 错误码表未收录，见下方 catch）
     *
     * @param instanceId 工作流实例 ID
     * @param approverId 审批人 ID
     * @param approved   是否通过
     * @param comment    审批意见
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public void approve(Long instanceId, Long approverId, boolean approved, String comment) {
        // 1. 悲观锁查询实例
        WorkflowInstance workflowInstance;
        try {
            workflowInstance = instanceMapper.selectByIdForUpdate(instanceId);
        } catch (PessimisticLockingFailureException e) {
            // 1205 等锁超时 / 1213 死锁（同属 PessimisticLockingFailureException）→ 统一翻译
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "该审批正在处理中,请勿重复操作");
        } catch (UncategorizedSQLException e) {
            // MySQL FOR UPDATE NOWAIT 冲突 → ER_LOCK_NOWAIT(3572)，SQLState=HY000，
            // 不在 Spring 的 MySQL 错误码表(仅 1205/1213)内，退化为 UncategorizedSQLException，须按错误码识别。
            // 否则会裸抛"系统错误"；只有前一个事务已提交后的重复请求才会命中下面的"已审批"提示。
            SQLException sqlEx = e.getSQLException();
            if (sqlEx == null || sqlEx.getErrorCode() != MYSQL_ERRNO_LOCK_NOWAIT) {
                throw e; // 其他未分类 SQL 异常不在此翻译，继续走 GlobalExceptionHandler
            }
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "该审批正在处理中,请勿重复操作");
        }
        ThrowUtils.throwIf(workflowInstance == null ||
                        !WorkFlowInstanceStatusEnum.PENDING.getValue().equals(workflowInstance.getStatus()),
                ErrorCode.OPERATION_ERROR, "工作流实例不存在");
        // 2. 加载工作流定义 —— 必须绑定实例创建时快照的 definitionId，
        //    不能重新按 spaceId 反查类型：管理员事后修改定义配置、或空间类型变更，
        //    都不应该影响正在进行中的实例的状态机行为（见审查报告 §2.3）
        WorkflowDefinition definition = definitionService.getById(workflowInstance.getDefinitionId());
        ThrowUtils.throwIf(definition == null, ErrorCode.OPERATION_ERROR, "工作流定义不存在");

        // 3. 获取当前步骤
        List<WorkflowStep> steps = definitionService.parseSteps(definition);
        int stepIdx = workflowInstance.getCurrentStep() - 1;
        ThrowUtils.throwIf(stepIdx < 0 || stepIdx >= steps.size(), ErrorCode.SYSTEM_ERROR, "工作流步骤索引越界: currentStep=" + workflowInstance.getCurrentStep());

        WorkflowStep currentStep = steps.get(stepIdx);

        // 4. 校验当前 审批人 的权限
        validateApprover(workflowInstance, currentStep, approverId);

        // 5. 记录审批 （DB 唯一性约束）
        try {
            WorkflowApproval approval = new WorkflowApproval();
            approval.setInstanceId(instanceId);
            approval.setStep(workflowInstance.getCurrentStep());
            approval.setStepName(currentStep.getName());
            approval.setApproverType(currentStep.getApproverType());
            approval.setApproverId(approverId);
            approval.setAction(approved ? WorkFlowActionTypeEnum.APPROVE.getValue() : WorkFlowActionTypeEnum.REJECT.getValue());
            approval.setComment(StrUtil.maxLength(comment, 500)); // 截取前 500 个字符
            approvalMapper.insert(approval);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "已审批，请勿重复操作");
        }

        // 6. 更新工作流实例状态，推动下一步
        if (approved) {
            if (workflowInstance.getCurrentStep() < steps.size()) {
                // 推动下一步，说明还没有结束
                workflowInstance.setCurrentStep(workflowInstance.getCurrentStep() + 1);
                int update = instanceMapper.updateById(workflowInstance);
                ThrowUtils.throwIf(update != 1, ErrorCode.SYSTEM_ERROR, "更新工作流实例失败");

                WorkflowStep nextStep = steps.get(workflowInstance.getCurrentStep() - 1);// 下一步

                // 事务提交之后再发通知，避免通知先于DB更新
                registerAfterCommit(() -> {
                    publishNotifyEvent(workflowInstance, nextStep);
                    eventPublisher.publishEvent(new WorkflowStepAdvancedEvent(this, workflowInstance, nextStep));
                });
            } else {
                // 工作流结束
                workflowInstance.setStatus(WorkFlowInstanceStatusEnum.APPROVED.getValue());
                int update = instanceMapper.updateById(workflowInstance);
                ThrowUtils.throwIf(update != 1, ErrorCode.SYSTEM_ERROR, "更新工作流实例失败");
                registerAfterCommit(() -> {
                            eventPublisher.publishEvent(new WorkflowCompleteEvent(this, workflowInstance, true));
                        }
                );
            }
        } else {
            // 拒绝，工作流结束
            workflowInstance.setStatus(WorkFlowInstanceStatusEnum.REJECTED.getValue());
            int update = instanceMapper.updateById(workflowInstance);
            ThrowUtils.throwIf(update != 1, ErrorCode.SYSTEM_ERROR, "更新工作流实例失败");
            registerAfterCommit(() -> {
                        eventPublisher.publishEvent(new WorkflowCompleteEvent(this, workflowInstance, false));
                    }
            );
        }

    }

    // ═══════════════════ 取消工作流 ═══════════════════

    /**
     * 取消进行中的工作流（管理员手动取消，或删除资源时的联动取消，见 审查 2.4）
     *
     * @param bizType 业务类型
     * @param bizId   资源 ID
     * @param reason  取消原因（写入日志，不对外展示）
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public void cancelPendingWorkflow(String bizType, Long bizId, String reason) {
        WorkflowInstance instance = instanceMapper.selectOne(
                new LambdaQueryWrapper<WorkflowInstance>()
                        .eq(WorkflowInstance::getBizType, bizType)
                        .eq(WorkflowInstance::getBizId, bizId)
                        .eq(WorkflowInstance::getStatus, WorkFlowInstanceStatusEnum.PENDING.getValue())
                        .last("LIMIT 1 FOR UPDATE"));
        if (instance == null) return; // 无进行中实例，幂等
        instance.setStatus(WorkFlowInstanceStatusEnum.CANCELED.getValue());
        int update = instanceMapper.updateById(instance);
        ThrowUtils.throwIf(update != 1, ErrorCode.SYSTEM_ERROR, "更新工作流实例失败");
        log.info("工作流已取消: bizType={}, bizId={}, instanceId={}, reason={}",
                bizType, bizId, instance.getId(), reason);

        // 取消后必须联动回滚资源状态（reviewStatus / visibility），
        // 否则资源会永久卡在 REVIEWING，参见 Z-plan/D-upgrade/audit 审查报告 §1.3。
        // 复用 approve() 拒绝分支同款事件，approved=false 触发 xxxService.onShareAuditResult 回退 visibility。
        registerAfterCommit(() ->
                eventPublisher.publishEvent(new WorkflowCancelledEvent(this, instance, false)));
    }

    /**
     * 撤销申请（以下场景触发：用户主动撤销申请）
     * <p>
     * 业务规则（见 WorkflowService 接口 Javadoc）：
     * - 仅 status=pending 的实例可撤回；
     * - 仅申请人本人可撤回，否则抛 NO_AUTH_ERROR；
     * - 撤回后资源 visibility 回退到 prevVisibility（事件驱动，与系统级取消复用同一套回滚逻辑）。
     *
     * @param bizType     业务类型
     * @param bizId       源资源 ID
     * @param applicantId 发起撤回的用户 ID（须与实例申请人一致）
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public void cancelByApplicant(String bizType, Long bizId, Long applicantId) {
        ThrowUtils.throwIf(bizType == null || bizId == null || applicantId == null,
                ErrorCode.PARAMS_ERROR, "撤回工作流失败，参数不完整");

        WorkflowInstance instance = instanceMapper.selectOne(
                new LambdaQueryWrapper<WorkflowInstance>()
                        .eq(WorkflowInstance::getBizType, bizType)
                        .eq(WorkflowInstance::getBizId, bizId)
                        .eq(WorkflowInstance::getStatus, WorkFlowInstanceStatusEnum.PENDING.getValue())
                        .last("LIMIT 1 FOR UPDATE"));
        ThrowUtils.throwIf(instance == null, ErrorCode.NOT_FOUND_ERROR, "没有正在进行中的审核申请，无需撤回");

        // 仅申请人本人可撤回，防止越权撤回他人申请
        ThrowUtils.throwIf(!applicantId.equals(instance.getApplicantId()),
                ErrorCode.NO_AUTH_ERROR, "仅申请人本人可撤回该审核申请");

        instance.setStatus(WorkFlowInstanceStatusEnum.CANCELED.getValue());
        int update = instanceMapper.updateById(instance);
        ThrowUtils.throwIf(update != 1, ErrorCode.SYSTEM_ERROR, "撤回工作流失败");
        log.info("用户主动撤回工作流: bizType={}, bizId={}, instanceId={}, applicantId={}",
                bizType, bizId, instance.getId(), applicantId);

        registerAfterCommit(() ->
                eventPublisher.publishEvent(new WorkflowCancelledEvent(this, instance, false)));
    }

    // ═══════════════════ 幂等查询 ═══════════════════

    /**
     * 查询资源是否有进行中的工作流实例
     *
     * @param bizType 业务类型
     * @param bizId   资源 ID
     * @return 实例 ID，无则返回 null
     */
    @Override
    public Long findPendingInstance(String bizType, Long bizId) {
        WorkflowInstance instance = instanceMapper.selectOne(
                new LambdaQueryWrapper<WorkflowInstance>()
                        .eq(WorkflowInstance::getBizType, bizType)
                        .eq(WorkflowInstance::getBizId, bizId)
                        .eq(WorkflowInstance::getStatus, WorkFlowInstanceStatusEnum.PENDING.getValue())
                        .last("LIMIT 1"));
        return instance != null ? instance.getId() : null;
    }

    /**
     * 查询资源是否有进行中的工作流实例
     *
     * @param bizType 业务类型
     * @param bizId   资源 ID
     * @return 实例，无则返回 null
     */
    @Override
    public WorkflowInstance findPendingInstanceObject(String bizType, Long bizId) {
        WorkflowInstance instance = instanceMapper.selectOne(
                new LambdaQueryWrapper<WorkflowInstance>()
                        .eq(WorkflowInstance::getBizType, bizType)
                        .eq(WorkflowInstance::getBizId, bizId)
                        .eq(WorkflowInstance::getStatus, WorkFlowInstanceStatusEnum.PENDING.getValue())
                        .last("LIMIT 1"));
        return instance;
    }

    /**
     * 注册事务提交后执行的任务
     *
     * @param action 任务
     */
    private void registerAfterCommit(Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        action.run();
                    }
                });
    }

    /**
     * 校验当前操作者是否有权审批该步骤。
     * <p>
     * 规则：
     * - system_admin 步骤：操作者必须是系统管理员
     * - space_admin 步骤：操作者是空间管理员，或系统管理员（系统管理员可越级审批）
     *
     * @param workflowInstance 工作流实例
     * @param currentStep      当前步骤
     * @param approverId       待审批人 ID
     */
    private void validateApprover(WorkflowInstance workflowInstance, WorkflowStep currentStep, Long approverId) {
        ThrowUtils.throwIf(approverId == null, ErrorCode.PARAMS_ERROR, "待审批人ID不能为空");
        User approveUser = userService.getById(approverId);
        ThrowUtils.throwIf(approveUser == null, ErrorCode.PARAMS_ERROR, "待审批人不存在");

        // 注意：这里不能写成 `if (approverTypeEnum != null) { switch ... }`。
        // 一旦 approverType 是未知/空值（配置被篡改、脏数据），该写法会导致 switch 被整体跳过，
        // 从而"什么权限都不校验就放行"（fail-open）。必须默认拒绝（fail-closed），
        // 未知类型统一在 default 分支抛异常，参见 Z-plan/D-upgrade/audit 审查报告 §1.2。
        WorkFlowReviewRoleEnum approverTypeEnum = WorkFlowReviewRoleEnum.getEnumByValue(currentStep.getApproverType());
        WorkFlowReviewRoleEnum safeApproverType = approverTypeEnum == null
                ? WorkFlowReviewRoleEnum.UNKNOWN
                : approverTypeEnum;
        switch (safeApproverType) {
            case SYSTEM_ADMIN ->
                    ThrowUtils.throwIf(!userService.isAdmin(approveUser), ErrorCode.OPERATION_ERROR, "当前步骤仅系统管理员可审批");
            case SPACE_ADMIN -> {
                // 系统管理员可以越级审批 空间管理员步骤
                if (userService.isAdmin(approveUser)) {
                    return;
                }
                Long spaceId = workflowInstance.getSpaceId();
                ThrowUtils.throwIf(spaceId == null, ErrorCode.OPERATION_ERROR, "当前步骤仅空间管理员可审批，但工作流实例未关联空间");
                SpaceUser spaceUser = spaceUserMapper.selectOne(
                        new LambdaQueryWrapper<SpaceUser>()
                                .eq(SpaceUser::getSpaceId, spaceId)
                                .eq(SpaceUser::getUserId, approverId)
                                .eq(SpaceUser::getSpaceRole, SpaceRoleEnum.ADMIN.getValue())
                );
                ThrowUtils.throwIf(spaceUser == null, ErrorCode.OPERATION_ERROR, "当前步骤仅空间管理员可审批，但待审批人不是该空间的管理员");
            }
            default ->
                    throw new BusinessException(ErrorCode.SYSTEM_ERROR, "未知的审批人类型: " + currentStep.getApproverType());
        }
    }

    /**
     * 发起跨空间共享审批（独立方法，不走 resolveWorkflowTypeBySpace 的自动判定）
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public WorkflowInstance startCrossSpaceShareAudit(
            String sourceBizType, Long sourceBizId, Long applicantId,
            Long sourceSpaceId, Long targetSpaceId) {

        // 1. 校验：源资源存在且已是 PASS 状态（审核中/被拒的资源不允许发起分享）
        ResourceInfo source = resourceRouter.getResourceInfo(sourceBizType, sourceBizId);
        ThrowUtils.throwIf(source == null, ErrorCode.NOT_FOUND_ERROR, "源资源不存在");
        // 通过 AuditableResource 接口查 reviewStatus（ResourceRouter 已有 getResourceInfo，但未返回 reviewStatus）
        AuditableResource auditable = resourceRouter.getAuditableResource(sourceBizType, sourceBizId);
        ThrowUtils.throwIf(auditable == null, ErrorCode.NOT_FOUND_ERROR, "源资源不存在");
        ThrowUtils.throwIf(ReviewStatusEnum.PASS.getValue() != (auditable.getReviewStatus()),
                ErrorCode.OPERATION_ERROR, "仅审核通过的资源可发起跨空间共享");

        // ── 2. 校验源空间必须是私人空间 ──
        Space sourceSpace = spaceService.getById(sourceSpaceId);
        ThrowUtils.throwIf(sourceSpace == null, ErrorCode.NOT_FOUND_ERROR, "源空间不存在");
        ThrowUtils.throwIf(SpaceTypeEnum.PRIVATE.getValue() != sourceSpace.getSpaceType(),
                ErrorCode.OPERATION_ERROR, "仅私人空间的资源可发起跨空间共享，团队空间资源请直接在该空间内上传");

        // ── 3. 校验目标空间存在且为团队空间 ──
        Space targetSpace = spaceService.getById(targetSpaceId);
        ThrowUtils.throwIf(targetSpace == null, ErrorCode.NOT_FOUND_ERROR, "目标空间不存在");
        ThrowUtils.throwIf(SpaceTypeEnum.TEAM.getValue() != (targetSpace.getSpaceType()),
                ErrorCode.PARAMS_ERROR, "目标空间必须是团队空间");

        // ── 4. 校验发起人是源资源 owner ──
        ThrowUtils.throwIf(!applicantId.equals(source.getAuthorId()),
                ErrorCode.NO_AUTH_ERROR, "仅资源所有者可发起跨空间共享");

        // ── 5. 防重复申请（同资源 + 同目标空间） ──
        ResourceSpaceApply existing = resourceSpaceApplyMapper.selectOne(
                new LambdaQueryWrapper<ResourceSpaceApply>()
                        .eq(ResourceSpaceApply::getBizType, sourceBizType)
                        .eq(ResourceSpaceApply::getBizId, sourceBizId)
                        .eq(ResourceSpaceApply::getTargetSpaceId, targetSpaceId));
        ThrowUtils.throwIf(existing != null, ErrorCode.PARAMS_ERROR, "已申请分享到该空间，请勿重复操作");

        // ── 6. 插入 resource_space_apply（status=pending） ──
        ResourceSpaceApply apply = new ResourceSpaceApply();
        apply.setBizType(sourceBizType);
        apply.setBizId(sourceBizId);
        apply.setSourceSpaceId(sourceSpaceId);
        apply.setTargetSpaceId(targetSpaceId);
        apply.setApplicantId(applicantId);
        apply.setStatus(WorkFlowInstanceStatusEnum.PENDING.getValue());
        int insertRS = resourceSpaceApplyMapper.insert(apply);
        ThrowUtils.throwIf(insertRS != 1, ErrorCode.SYSTEM_ERROR, "插入 resource_space_apply 失败");

        // ── 7. 启动工作流 ──
        WorkflowDefinition definition = definitionService.getByType(WorkFlowReviewTypeEnum.CROSS_SPACE_SHARE_REVIEW.getValue());
        ThrowUtils.throwIf(definition == null, ErrorCode.PARAMS_ERROR, "工作流定义不存在或已禁用");

        WorkflowInstance instance = new WorkflowInstance();
        instance.setDefinitionId(definition.getId());
        instance.setBizType(WorkflowBizTypeEnum.RESOURCE_SHARE.getValue());
        instance.setBizId(apply.getId());
        instance.setApplicantId(applicantId);
        instance.setSpaceId(targetSpaceId);
        instance.setStatus(WorkFlowInstanceStatusEnum.PENDING.getValue());
        instance.setCurrentStep(1);
        int insertWFI = instanceMapper.insert(instance);
        ThrowUtils.throwIf(insertWFI != 1, ErrorCode.SYSTEM_ERROR, "插入 workflow_instance 失败");

        List<WorkflowStep> steps = definitionService.parseSteps(definition);
        publishNotifyEvent(instance, steps.get(0));
        return instance;
    }

    /**
     * 异步通知审批人
     *
     * @param instance 工作流实例
     * @param step     工作流步骤
     */
    @Async
    protected void publishNotifyEvent(WorkflowInstance instance, WorkflowStep step) {
        // 发布 WorkflowNotifyEvent → WorkflowEventListener 监听后调用 NotificationService
        // 通知实现见 §八（依赖 消息中心与微信推送方案.md 的 NotificationService）
        eventPublisher.publishEvent(new WorkflowNotifyEvent(this, instance, step));
    }

    // ═══════════════════ AI 审核回填 ═══════════════════
    // aiSuggestion 列宽（VARCHAR(200)，2026-08-07 由 20 扩容）——LLM reason 不可控，统一在此截断兜底
    private static final int AI_SUGGESTION_MAX_LEN = 200;

    /**
     * 回填 AI 审核结果（建议 + 审核摘要）
     *
     * @param instanceId     工作流实例 ID
     * @param aiSuggestion   AI 建议（approve / reject / manual_review）
     * @param aiAuditSummary AI 审核摘要（文本）
     */
    @Override
    public void updateAiSummary(Long instanceId, String aiSuggestion, String aiAuditSummary) {
        ThrowUtils.throwIf(instanceId == null, ErrorCode.PARAMS_ERROR, "instanceId 不能为空");
        ThrowUtils.throwIf(aiSuggestion == null, ErrorCode.PARAMS_ERROR, "aiSuggestion 不能为空");
        ThrowUtils.throwIf(aiAuditSummary == null, ErrorCode.PARAMS_ERROR, "aiAuditSummary 不能为空");
        LambdaUpdateWrapper<WorkflowInstance> uw = new LambdaUpdateWrapper<>();
        uw.eq(WorkflowInstance::getId, instanceId)
                .eq(WorkflowInstance::getStatus, WorkFlowInstanceStatusEnum.PENDING.getValue())    // 只回填 pending 实例
                .set(WorkflowInstance::getAiSuggestion, truncateAiSuggestion(aiSuggestion))
                .set(WorkflowInstance::getAiAuditSummary, aiAuditSummary);
        int updated = instanceMapper.update(null, uw);
        if (updated == 0) {
            log.info("[Workflow] updateAiSummary 无生效行（实例已终态或不存在）: instanceId={}", instanceId);
        }
    }

    /**
     * aiSuggestion 超长截断兜底：超 200 字符截断加省略号，避免 Data too long 炸列。
     * 仅截建议列；reason 全文在 aiAuditSummary（TEXT）中完整保留，管理端详情展示不受影响。
     */
    private String truncateAiSuggestion(String s) {
        if (s == null || s.length() <= AI_SUGGESTION_MAX_LEN) {
            return s;
        }
        String cut = s.substring(0, AI_SUGGESTION_MAX_LEN - 1);
        // 避免切断代理对（emoji 占 2 个 char）
        if (Character.isHighSurrogate(cut.charAt(cut.length() - 1))) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "…";
    }

    /**
     *  根据业务类型和业务 ID 获取资源信息
     * @param bizType 资源
     * @param bizId 资源 id
     * @return 资源信息
     */
    @Override
    public ResourceInfo getResourceInfo(String bizType, Long bizId) {
        return resourceRouter.getResourceInfo(bizType, bizId);
    }
}