package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowApprovalQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowApproval;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.WorkflowApprovalVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.WorkflowApprovalMapper;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.WorkflowApprovalService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 工作流审批记录 Service 实现
 *
 * @author yzh
 * @since 2026/7/27
 */
@Service
public class WorkflowApprovalServiceImpl extends ServiceImpl<WorkflowApprovalMapper, WorkflowApproval> implements WorkflowApprovalService {

    @Resource
    private UserService userService;

    /**
     * 查询指定工作流实例的审批历史  -->  提供给 WorkflowInstanceService.getDetail 调用
     *
     * @param instanceId 工作流实例 ID
     * @return 按步骤升序排列的审批记录列表，无记录时返回空 List
     */
    @Override
    public List<WorkflowApprovalVO> listByInstanceId(Long instanceId) {
        List<WorkflowApproval> approvals = list(
                new LambdaQueryWrapper<WorkflowApproval>()
                        .eq(WorkflowApproval::getInstanceId, instanceId)
                        .orderByAsc(WorkflowApproval::getStep));

        if (approvals.isEmpty()) {
            return Collections.emptyList();
        }

        // 批量查审批人（对齐 getVideoVOPage 的 N+1 → IN 优化模式）
        Set<Long> approverIds = approvals.stream()
                .map(WorkflowApproval::getApproverId)
                .collect(Collectors.toSet());
        Map<Long, UserVO> approverMap = userService.listByIds(approverIds).stream()
                .collect(Collectors.toMap(User::getId, userService::getUserVO));

        return approvals.stream()
                .map(approval -> {
                    WorkflowApprovalVO vo = WorkflowApprovalVO.objToVo(approval);
                    vo.setApprover(approverMap.get(approval.getApproverId()));
                    return vo;
                })
                .collect(Collectors.toList());
    }

    /**
     * 获取工作流审批记录
     * <p>
     *
     * @param request 查询条件
     * @return 工作流审批记录
     */
    @Override
    public Page<WorkflowApprovalVO> getWorkflowApprovalPage(WorkflowApprovalQueryRequest request) {
        // 1. 查询审批记录 （针对某一项 工作流 实例）
        ThrowUtils.throwIf(request == null || request.getInstanceId() == null, ErrorCode.PARAMS_ERROR, "工作流实例不能为空");
        QueryWrapper<WorkflowApproval> queryWrapper = getQueryWrapper(request);
        queryWrapper.orderByAsc("step");
        Page<WorkflowApproval> page = this.page(new Page<>(request.getCurrent(), request.getPageSize()), queryWrapper);
        List<WorkflowApproval> approvals = page.getRecords();
        if (approvals.isEmpty()) {
            return new Page<>();
        }
        // 2. 批量查审批人（1 次 IN 查询，对齐 getVideoVOPage 优化模式）
        Set<Long> approverIds = approvals.stream()
                .map(WorkflowApproval::getApproverId)
                .collect(Collectors.toSet());

        // 3. 批量填充审批人信息
        Map<Long, UserVO> approverMap = userService.listByIds(approverIds)
                .stream()
                .collect(Collectors.toMap(User::getId, userService::getUserVO));

        // 4. 转换为 VO 并填充审批人信息
        List<WorkflowApprovalVO> voList = approvals.stream()
                .map(approval -> {
                    WorkflowApprovalVO vo = WorkflowApprovalVO.objToVo(approval);
                    vo.setApprover(approverMap.get(approval.getApproverId()));
                    return vo;
                })
                .toList();

        // 5. 返回
        Page<WorkflowApprovalVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(voList);
        return voPage;

    }

    /**
     * 构建查询条件
     */
    private QueryWrapper<WorkflowApproval> getQueryWrapper(WorkflowApprovalQueryRequest request) {
        QueryWrapper<WorkflowApproval> queryWrapper = new QueryWrapper<>();
        if (request == null) {
            return queryWrapper;
        }
        Long id = request.getId();
        Long instanceId = request.getInstanceId();
        Integer step = request.getStep();
        String stepName = request.getStepName();
        String approverType = request.getApproverType();
        Long approverId = request.getApproverId();
        String action = request.getAction();
        String searchText = request.getSearchText();
        Date startTime = request.getStartTime();
        Date endTime = request.getEndTime();
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();


        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjectUtil.isNotEmpty(instanceId), "instanceId", instanceId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(step), "step", step);
        queryWrapper.eq(StrUtil.isNotBlank(stepName), "stepName", stepName);
        queryWrapper.eq(StrUtil.isNotBlank(approverType), "approverType", approverType);
        queryWrapper.eq(ObjectUtil.isNotEmpty(approverId), "approverId", approverId);
        queryWrapper.eq(StrUtil.isNotBlank(action), "action", action);
        queryWrapper.ge(ObjUtil.isNotEmpty(startTime), "updateTime", startTime);
        queryWrapper.lt(ObjUtil.isNotEmpty(endTime), "updateTime", endTime);

        // 模糊查询
        if (StrUtil.isNotBlank(searchText)) {
            queryWrapper.and(wrapper -> wrapper.like("stepName", searchText)
                    .or().like("comment", searchText));
        }
        // 排序
        // 动态排序（借鉴 Category 的排序模式）
        if (StrUtil.isNotBlank(sortField)) {
            ThrowUtils.throwIf(
                    !SortFieldsConstant.WORKFLOW__ALLOWED_SORT_FIELDS.contains(sortField),
                    ErrorCode.PARAMS_ERROR, "非法排序字段"
            );
            queryWrapper.orderBy(StrUtil.isNotBlank(sortField), "ascend".equals(sortOrder), sortField);
        }
        return queryWrapper;
    }

}
