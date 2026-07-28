package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowApproval;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author yzh
 * @description 针对表【workflow_approval(工作流审批记录表)】的数据库操作Mapper
 * @createDate 2026-07-27 14:43:16
 * @Entity com.yzh.aizhikuresourcebackend.domain.entity.WorkflowApproval
 */
@Mapper
public interface WorkflowApprovalMapper extends BaseMapper<WorkflowApproval> {
// 唯一约束 uk_instance_step_approver 已在 DB 层兜底，代码层捕获 DuplicateKeyException
}




