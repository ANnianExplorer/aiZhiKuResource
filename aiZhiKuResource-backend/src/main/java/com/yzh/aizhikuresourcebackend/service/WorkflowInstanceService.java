package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowInstanceQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowMyListRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.WorkflowInstanceVO;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.WorkflowStatsVO;

/**
 * 工作流实例 Service
 * <p>
 * 职责：
 * - WorkflowInstance 表的 CRUD（继承 IService）
 * - 查询条件构建（getQueryWrapper / getQueryWrapperForApplicant）
 * - 分页列表查询 + VO 批量组装（listForApprover / listByApplicant）
 * - 单条详情查询（getDetail，含审批历史）
 * <p>
 * 注意：引擎操作（startAudit / approve / cancel）在 WorkflowService 中，不在此处。
 *
 * @author yzh
 * @since 2026/7/27
 */
public interface WorkflowInstanceService extends IService<WorkflowInstance> {

    // ═══════════════════ 查询条件构建 ═══════════════════

    /**
     * 管理端查询条件构建（对齐 VideoService.getQueryWrapper 模式）
     * <p>
     * 字段映射：
     * bizType     → workflow_instance.bizType = ?
     * statusList  → workflow_instance.status IN (...)，空则查全部
     * applicantId → workflow_instance.applicantId = ?
     * spaceId     → workflow_instance.spaceId = ?（Controller 层注入，空间管理员专用）
     * 默认按 createTime 倒序
     */
    QueryWrapper<WorkflowInstance> getQueryWrapper(WorkflowInstanceQueryRequest request);

    /**
     * 用户端"我的申请"查询条件构建
     * <p>
     * applicantId 必须由 Controller 从 JWT 上下文注入（非空断言，防越权）
     * queryType :
     * PENDING("待审核", "pending"),
     * APPROVED("已通过", "approved"),
     * REJECTED("已拒绝", "rejected"),
     * CANCELED("已取消", "canceled");
     */
    LambdaQueryWrapper<WorkflowInstance> getQueryWrapperForApplicant(WorkflowMyListRequest request,
                                                                     Long applicantId);

    // ═══════════════════ 分页列表（含 VO 批量组装） ═══════════════════

    /**
     * 管理端工作流列表（含权限过滤 + 批量 VO 组装）
     * <p>
     * 权限过滤规则：
     * - 系统管理员：查看全部（不追加空间限制）
     * - 空间管理员：仅查看自己管理的空间下的工作流实例
     * <p>
     * VO 批量组装（参考 getVideoVOPage，N+1 → 固定次数 IN 查询）：
     * 1. 按 bizType 分组批量查资源信息（resourceTitle / resourceThumbnail）
     * 2. 批量查申请人 UserVO
     * 3. 批量查空间名称
     * 4. Caffeine 缓存解析 currentStepName（零 DB 查询）
     *
     * @param request    查询参数（statusList 决定查待审/历史/全部）
     * @param approverId 当前操作人 ID（用于角色判断和空间过滤）
     * @return 分页 VO 列表
     */
    Page<WorkflowInstanceVO> listForApprover(WorkflowInstanceQueryRequest request, Long approverId);

    /**
     * 用户端"我的申请"分页列表（含批量 VO 组装）
     * <p>
     * userId 由 Controller 从 JWT 上下文强制注入，不信任前端传入。
     * queryType Tab 过滤逻辑见 getQueryWrapperForApplicant。
     * <p>
     * VO 批量组装（与 listForApprover 相同策略）：
     * 1. 按 bizType 分组批量查资源信息
     * 2. Caffeine 缓存解析 currentStepName
     * 注：用户列表不查空间名称（用户视角不需要展示）
     *
     * @param request 查询参数
     * @param userId  当前登录用户 ID
     * @return 分页 VO 列表
     */
    Page<WorkflowInstanceVO> listByUserApply(WorkflowMyListRequest request, Long userId);

    // ═══════════════════ 详情 ═══════════════════

    /**
     * 获取工作流实例详情（含审批历史），用户端和管理端通用
     * <p>
     * 实现步骤：
     * 1. 查询 WorkflowInstance（不存在抛 NOT_FOUND）
     * 2. 权限校验：viewerId 必须是申请人本人 / 系统管理员 / 该实例所属空间的空间管理员之一，否则抛 NO_AUTH_ERROR
     * 3. 组装基础 VO（objToVo）
     * 4. 填充资源信息（resourceTitle / resourceThumbnail）
     * 5. 填充申请人 UserVO
     * 6. 填充 currentStepName（Caffeine 缓存）
     * 7. 填充 approvalRecords（委托 WorkflowApprovalService.listByInstanceId，内部批量查审批人）
     *
     * @param instanceId 工作流实例 ID
     * @param viewerId   当前调用者 ID（由 Controller 从 JWT 上下文注入，不信任前端传入）
     * @return 完整 WorkflowInstanceVO（含 approvalRecords）
     */
    WorkflowInstanceVO getDetail(Long instanceId, Long viewerId);

    // ═══════════════════  统计  ═══════════════════

    /**
     * 获取工作流审批统计（按状态分组计数）
     * 权限收敛逻辑与 listForApprover 一致：
     * - 系统管理员：查看全部；
     * - 空间管理员：仅统计其管理的空间下的实例。
     *
     * @param viewerId 当前操作人 ID（用于角色判断和空间过滤）
     * @param spaceId  空间 ID（Controller 层注入，空间管理员专用）
     * @return 工作流审批统计
     */
    WorkflowStatsVO getStats(Long viewerId, Long spaceId);
}
