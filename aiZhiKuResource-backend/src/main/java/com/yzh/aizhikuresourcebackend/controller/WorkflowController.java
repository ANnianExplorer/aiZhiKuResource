package com.yzh.aizhikuresourcebackend.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowMyListRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowRevokeRequest;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.CrossSpaceShareCheckVO;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.WorkflowInstanceVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.ResourceSpaceApplyService;
import com.yzh.aizhikuresourcebackend.service.WorkflowInstanceService;
import com.yzh.aizhikuresourcebackend.service.WorkflowService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

/**
 * 工作流 Controller
 *
 * @author yzh
 * @since 2026/7/28
 */
@RestController
@RequestMapping("/workflow")
@Slf4j
public class WorkflowController {

    @Resource
    private WorkflowService workflowService;

    @Resource
    private WorkflowInstanceService workflowInstanceService;

    @Resource
    private ResourceSpaceApplyService resourceSpaceApplyService;


    /**
     * 用户主动撤回 申请
     */
    @PostMapping("/revoke")
    public BaseResponse<Boolean> cancelPendingWorkflow(@RequestBody @Valid WorkflowRevokeRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        Long applicantId = UserContext.getUserId();
        workflowService.cancelByApplicant(request.getBizType(), request.getBizId(), applicantId);
        return ResultUtils.success(true);
    }

    /**
     * 用户查询自己的申请
     */
    @PostMapping("/myApply")
    public BaseResponse<Page<WorkflowInstanceVO>> listForApplicant(@RequestBody @Valid WorkflowMyListRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        Long userId = UserContext.getUserId();
        Page<WorkflowInstanceVO> page = workflowInstanceService.listByUserApply(request, userId);
        return ResultUtils.success(page);
    }

    /**
     * 获取详情
     */
    @GetMapping("/{id}")
    public BaseResponse<WorkflowInstanceVO> getWorkflowInstanceById(@PathVariable("id") Long id) {
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMS_ERROR, "工作流实例 ID 不能为空");
        Long viewerId = UserContext.getUserId();
        WorkflowInstanceVO instanceVO = workflowInstanceService.getDetail(id, viewerId);
        return ResultUtils.success(instanceVO);
    }

    /**
     * 检查资源是否已跨空间共享到团队空间
     */
    @GetMapping("/cross-space-share/check")
    public BaseResponse<CrossSpaceShareCheckVO> checkCrossSpaceShare(
            @RequestParam String bizType, @RequestParam Long bizId) {
        ThrowUtils.throwIf(bizType == null || bizId == null, ErrorCode.PARAMS_ERROR, "参数不能为空");
        CrossSpaceShareCheckVO vo = resourceSpaceApplyService.checkCrossSpaceShare(bizType, bizId);
        return ResultUtils.success(vo);
    }
}