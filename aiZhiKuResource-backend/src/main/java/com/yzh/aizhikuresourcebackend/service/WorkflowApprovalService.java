package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowApprovalQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowApproval;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.WorkflowApprovalVO;

import java.util.List;

/**
 * 工作流审批记录 Service
 * <p>
 * 职责：
 * - WorkflowApproval 表的 CRUD（继承 IService）
 * - 查询指定工作流实例的审批历史并组装 VO（含批量查询审批人 UserVO）
 *
 * @author yzh
 * @since 2026/7/27
 */
public interface WorkflowApprovalService extends IService<WorkflowApproval> {

    /**
     * 查询指定工作流实例的审批历史，并批量填充审批人信息
     *
     * @param request 查询请求参数
     * @return 工作流审批记录列表
     */
    Page<WorkflowApprovalVO> getWorkflowApprovalPage(WorkflowApprovalQueryRequest request);

    /**
     * 查询指定实例的审批历史，按 step 升序，批量填充审批人 UserVO（1 次 IN 查询）
     * 供 WorkflowInstanceService.getDetail 调用，不单独暴露 Controller 接口
     */
    List<WorkflowApprovalVO> listByInstanceId(Long instanceId);
}
