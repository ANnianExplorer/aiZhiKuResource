package com.yzh.aizhikuresourcebackend.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.*;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowDefinition;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.WorkflowApprovalVO;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.WorkflowInstanceVO;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.WorkflowStatsVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.WorkflowApprovalService;
import com.yzh.aizhikuresourcebackend.service.WorkflowDefinitionService;
import com.yzh.aizhikuresourcebackend.service.WorkflowInstanceService;
import com.yzh.aizhikuresourcebackend.service.WorkflowService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

/**
 * 管理端工作流控制器
 * 主要提供工作流审批、工作流定义、工作流实例相关接口
 * @author yzh
 * @since 2026/7/27
 */
@RestController
@RequestMapping("/admin/workflow")
@Slf4j
public class AdminWorkflowController {

    @Resource
    private WorkflowService workflowService;

    @Resource
    private WorkflowApprovalService workflowApprovalService;

    @Resource
    private WorkflowInstanceService workflowInstanceService;

    @Resource
    private WorkflowDefinitionService workflowDefinitionService;

    // =================  工作流审批相关接口  =================
    /**
     * 审批操作（通过 / 拒绝）
     * validateApprover 内部会严格校验当前操作者对该步骤的权限
     */
    @PostMapping("/approve")
    public BaseResponse<Boolean> approve(@RequestBody @Valid WorkflowApproveRequest request) {
        Long approverId = UserContext.getUserId();
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        workflowService.approve(request.getInstanceId(), approverId, request.isApproved(), request.getComment());
        return ResultUtils.success(true);
    }
    /**
     * 取消进行中的工作流（系统级，不校验申请人）
     * 仅系统管理员可操作：取消动作会强制终止在途审核并回滚资源状态，影响面大，不能对空间管理员开放。
     */
    @PostMapping("/cancel")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> cancelPendingWorkflow(@RequestBody WorkflowCancelRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        workflowService.cancelPendingWorkflow(request.getBizType(), request.getBizId(), request.getReason());
        return ResultUtils.success(true);
    }

    /**
     * 发起跨空间共享（私人空间资源 → 团队空间）
     * <p>
     * 权限：任何登录用户均可发起（service 层内部校验申请人是否为资源 owner + 空间类型合法性）
     * 无需 @AuthCheck 注解，JwtInterceptor 已拦截未登录用户。
     */
    @PostMapping("/crossSpaceShare")
    public BaseResponse<Long> crossSpaceShare(@RequestBody @Valid CrossSpaceShareRequest request) {
        Long applicantId = UserContext.getUserId();
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        WorkflowInstance instance = workflowService.startCrossSpaceShareAudit(
                request.getSourceBizType(), request.getSourceBizId(),
                applicantId, request.getSourceSpaceId(), request.getTargetSpaceId());
        return ResultUtils.success(instance.getId());
    }


    // =================  工作流审批记录相关接口  =================
    /**
     * 获取工作流审批记录 --- 全部
     */
    // todo 暂时先给系统管理员看，空间管理员等会再开放
    @PostMapping("/approvals")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<WorkflowApprovalVO>> workflowApprovalPage(WorkflowApprovalQueryRequest request) {
        Page<WorkflowApprovalVO> workflowApprovalPage = workflowApprovalService.getWorkflowApprovalPage(request);
        return ResultUtils.success(workflowApprovalPage);
    }


    // ================  工作流定义相关接口  =================

    /**
     * 获取工作流定义详情（仅系统管理员：定义配置涉及审批人类型等敏感规则）
     */
    @GetMapping("/definition/{id}")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<WorkflowDefinition> getWorkflowDefinitionById(@PathVariable("id") Long id) {
        WorkflowDefinition workflowDefinition = workflowDefinitionService.getDefinitionById(id);
        return ResultUtils.success(workflowDefinition);
    }

    /**
     * 更新工作流定义（仅系统管理员）
     */
    @PostMapping("/definition/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateWorkflowDefinition(@RequestBody @Valid WorkflowDefinitionUpdateRequest request) {
        workflowDefinitionService.updateDefinition(request);
        return ResultUtils.success(true);
    }

    /**
     * 获取工作流定义列表（仅系统管理员）
     * 注：原来是 @GetMapping + @RequestBody，GET 请求体会被大多数网关/HTTP 客户端丢弃，
     * 导致查询条件实际永远收不到，已改为 POST，与项目内其它分页列表接口约定保持一致。
     */
    @PostMapping("/definition/list")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<WorkflowDefinition>> listWorkflowDefinitions(@RequestBody @Valid WorkflowDefinitionQueryRequest request) {
        Page<WorkflowDefinition> workflowDefinitionPage = workflowDefinitionService.listDefinitions(request);
        return ResultUtils.success(workflowDefinitionPage);
    }

    /**
     * 更新工作流定义状态（仅系统管理员）
     */
    @PostMapping("/definition/updateStatus")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateWorkflowDefinitionStatus(@RequestBody @Valid WorkflowDefinitionStatusRequest request) {
        workflowDefinitionService.updateDefinitionStatus(request.getId(), request.getStatus());
        return ResultUtils.success(true);
    }

    // ============== 工作流实例 ==============

    /**
     * 获取工作流实例列表（系统管理员可查看所有，空间管理员仅可查看自己管理空间的）
     * 权限收敛逻辑见 WorkflowInstanceServiceImpl#listForApprover，不在 Controller 层用
     * @AuthCheck(mustRole=admin) 一刀切，因为空间管理员（系统角色是普通 user）也需要访问本接口。
     */
    @PostMapping("/instance/list")
    public BaseResponse<Page<WorkflowInstanceVO>> listWorkflowInstances(@RequestBody @Valid WorkflowInstanceQueryRequest request) {
        Long userId = UserContext.getUserId();
        Page<WorkflowInstanceVO> page = workflowInstanceService.listForApprover(request, userId);
        return ResultUtils.success(page);
    }

    /**
     * 获取详情（权限校验见 WorkflowInstanceServiceImpl#getDetail：申请人本人 / 系统管理员 / 空间管理员三选一）
     */
    @GetMapping("/instance/{id}")
    public BaseResponse<WorkflowInstanceVO> getWorkflowInstanceById(@PathVariable("id") Long id) {
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMS_ERROR, "工作流实例 ID 不能为空");
        Long viewerId = UserContext.getUserId();
        WorkflowInstanceVO instanceVO = workflowInstanceService.getDetail(id, viewerId);
        return ResultUtils.success(instanceVO);
    }

    /**
     * 获取工作流审批统计（按状态分组计数：待审批/已通过/已拒绝/已取消）
     */
    @GetMapping("/instance/stats")
    public BaseResponse<WorkflowStatsVO> getWorkflowStats(@RequestParam(required = false) Long spaceId) {
        Long viewerId = UserContext.getUserId();
        WorkflowStatsVO stats = workflowInstanceService.getStats(viewerId, spaceId);
        return ResultUtils.success(stats);
    }
}