package com.yzh.aizhikuresourcebackend.service;

import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;

/**
 * 工作流引擎 Service（状态机层）
 * <p>
 * 职责：仅负责工作流生命周期的状态转换：
 * - 创建（startAudit）
 * - 推进（approve 通过/拒绝）
 * - 取消（cancelPendingWorkflow 系统级 / cancelByApplicant 用户主动撤回）
 * - 幂等查询（findPendingInstance）
 * <p>
 * 不在此处处理：
 * - 任何 VO 组装    → WorkflowInstanceService / WorkflowApprovalService
 * - 工作流定义缓存  → WorkflowDefinitionService
 * - 分页列表查询    → WorkflowInstanceService
 *
 * @author yzh
 * @since 2026/7/27
 */
public interface WorkflowService {

    /**
     * 启动审核工作流（上传资源 / 编辑资源后调用）
     * <p>
     * 幂等保障：bizType + bizId 唯一约束（DB UNIQUE KEY uk_biz），重复提交直接抛 OPERATION_ERROR。
     * 事务：整个方法在同一事务内，由 ReviewWorkflowBridge.bridgeAfterCommit 在外层事务 afterCommit 后调用。
     *
     * @param bizType        资源类型（ResourceTypeEnum.getValue()：picture / document / video）
     * @param bizId          资源主键 ID
     * @param applicantId    申请人用户 ID
     * @param spaceId        所属空间 ID（null = 公共库，决定路由到哪种工作流定义）
     * @param prevVisibility 提交前的 visibility（REVIEWING 期间需回退时使用；编辑场景传旧值，上传场景传 null）
     * @return 新创建的 WorkflowInstance（id 已赋值）
     */
    WorkflowInstance startAudit(String bizType, Long bizId,
                                Long applicantId, Long spaceId, String prevVisibility);

    /**
     * 执行审批（通过 / 拒绝）
     * <p>
     * 实现要点：
     * 1. 验证 instanceId 存在且 status = pending（乐观幂等检查）
     * 2. 验证 approverId 有本步骤审批权（角色校验：系统管理员 / 空间管理员）
     * 3. 写入 workflow_approval 记录
     * 4. approved=true → 步骤推进 or 终态 APPROVED；approved=false → 终态 REJECTED
     * 5. 终态时通过 ApplicationEventPublisher 发布 WorkflowStepAdvancedEvent 驱动后续业务（改 visibility）
     *
     * @param instanceId 工作流实例 ID
     * @param approverId 审批人用户 ID（从 JWT 上下文取，不信任前端传入）
     * @param approved   true=通过，false=拒绝
     * @param comment    审批意见（可为空）
     */
    void approve(Long instanceId, Long approverId, boolean approved, String comment);

    /**
     * 取消进行中的工作流（系统级，不校验申请人）
     * <p>
     * 调用场景：
     * - 资源被物理删除时（deleteResource → cancelPendingWorkflow）
     * - 空间解散时级联取消（spaceService.dissolve）
     *
     * @param bizType 资源类型
     * @param bizId   资源主键 ID
     * @param reason  取消原因（写入 workflow_approval.comment）
     */
    void cancelPendingWorkflow(String bizType, Long bizId, String reason);

    /**
     * 用户主动撤回（需校验申请人身份）
     * <p>
     * 业务规则：
     * - 仅 status=pending 的实例可撤回
     * - 仅申请人本人可撤回（approverId ≠ applicantId 时抛 NO_AUTH_ERROR）
     * - 撤回后资源 visibility 回退到 prevVisibility（由事件驱动）
     *
     * @param bizType     资源类型
     * @param bizId       资源主键 ID
     * @param applicantId 发起撤回的用户 ID（从 JWT 上下文取）
     */
    void cancelByApplicant(String bizType, Long bizId, Long applicantId);

    /**
     * 查询进行中的工作流实例 ID
     * <p>
     * 幂等保障：bizType + bizId 唯一约束（DB UNIQUE KEY uk_biz），重复查询直接返回 null。
     *
     * @param bizType 源资源类型
     * @param bizId   源资源 ID
     * @return 进行中的工作流实例 ID
     */
    Long findPendingInstance(String bizType, Long bizId);

    /**
     * 查询进行中的工作流实例
     * <p>
     * 幂等保障：bizType + bizId 唯一约束（DB UNIQUE KEY uk_biz），重复查询直接返回 null。
     *
     * @param bizType 源资源类型
     * @param bizId   源资源 ID
     * @return 进行中的工作流实例
     */
    WorkflowInstance findPendingInstanceObject(String bizType, Long bizId);

    /**
     * 发起跨空间共享审批（独立入口，不走 resolveWorkflowTypeBySpace 自动判定）
     * <p>
     * 校验规则（任一不满足即抛异常）：
     * - 源资源存在且审核状态为 PASS
     * - 源空间必须为私人空间（PRIVATE）
     * - 目标空间必须为团队空间（TEAM）
     * - 发起人必须是源资源的 owner
     * - 同一资源 + 同一目标空间不可重复申请
     * <p>
     * 事务内执行：插入 resource_space_apply → 插入 workflow_instance → 发布通知事件
     *
     * @param sourceBizType 源资源类型（picture / document / video）
     * @param sourceBizId   源资源 ID
     * @param applicantId   申请人用户 ID
     * @param sourceSpaceId 源空间 ID
     * @param targetSpaceId 目标团队空间 ID
     * @return 新创建的 WorkflowInstance
     */
    WorkflowInstance startCrossSpaceShareAudit(String sourceBizType, Long sourceBizId,
                                               Long applicantId, Long sourceSpaceId,
                                               Long targetSpaceId);


    /**
     * 回填 AI 预审摘要到已存在的 pending 工作流实例（幂等，多次调用等价）
     *
     * @param instanceId     工作流实例 ID
     * @param aiSuggestion   AI 预审建议
     * @param aiAuditSummary AI 预审摘要
     */
    void updateAiSummary(Long instanceId, String aiSuggestion, String aiAuditSummary);

    /**
     * 获取资源信息
     *
     * @param bizType 资源类型
     * @param bizId   资源 ID
     * @return 资源信息
     */
    ResourceInfo getResourceInfo(String bizType, Long bizId);
}
