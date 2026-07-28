package com.yzh.aizhikuresourcebackend.domain.vo.workflow;

import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowApproval;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowActionTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowReviewRoleEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.util.Date;

/**
 * 工作流审批记录 VO（嵌套在 WorkflowInstanceVO.approvalRecords 中，用于详情页展示审批历史）
 * <p>
 * 设计原则：
 * - instanceId 在嵌套使用时冗余，但在审批记录明细独立查询时必需（用于回查实例详情）
 * - approverType 原始枚举值不下发（前端只需中文标签 approverTypeText 用于展示）
 * - approverId 保留（对齐 PictureVO.userId 惯例，approver.id 同值但各有用途）
 * - action 原始值保留（前端据此决定样式：通过=绿色，拒绝=红色）
 *
 * @author yzh
 * @since 2026/7/27
 */
@Data
public class WorkflowApprovalVO implements Serializable {

    /**
     * 审批记录 ID（列表 key）
     */
    private Long id;

    /**
     * 所属工作流实例 ID（审批记录明细独立查询时用于回查实例详情）
     */
    private Long instanceId;

    /**
     * 步骤序号（从 1 开始，用于进度展示）
     */
    private Integer step;

    /**
     * 步骤名称（冗余存储，来自 WorkflowApproval.stepName）
     * 例："团队管理员审核"、"系统管理员终审"
     */
    private String stepName;

    /**
     * 审批人类型中文标签（"系统管理员" / "团队空间管理员"）
     * objToVo 时通过 WorkFlowReviewRoleEnum.getEnumByValue 推导，无需原始 approverType 值
     */
    private String approverTypeText;

    /**
     * 审批人用户 ID（保留原始 ID，对齐项目惯例）
     */
    private Long approverId;

    /**
     * 审批动作原始值：approve / reject
     * 保留原始值供前端做样式判断（通过=绿色，拒绝=红色）
     */
    private String action;

    /**
     * 审批动作中文标签："通过" / "拒绝"
     * objToVo 时自动推导
     */
    private String actionText;

    /**
     * 审批意见（可为空）
     */
    private String comment;

    /**
     * 审批时间（workflow_approval 表无 updateTime，以 createTime 为准）
     */
    private Date createTime;

    /**
     * 审批人用户信息（含 userName / userAvatar，对齐 PictureVO.user 命名惯例）
     * Service 层批量 IN 查询 User 表后填入，objToVo 时为 null
     */
    private UserVO approver;

    private static final long serialVersionUID = 1L;

    /**
     * 实体 → VO 基础字段转换
     * approver (UserVO) 需在 Service 中批量查询后填入
     */
    public static WorkflowApprovalVO objToVo(WorkflowApproval approval) {
        if (approval == null) return null;
        WorkflowApprovalVO vo = new WorkflowApprovalVO();
        BeanUtils.copyProperties(approval, vo);
        // 审批动作中文标签
        vo.setActionText(WorkFlowActionTypeEnum.APPROVE.getValue().equals(approval.getAction()) ? "通过" : "拒绝");
        // 审批人类型中文标签（复用枚举，不下发原始值）
        WorkFlowReviewRoleEnum roleEnum = WorkFlowReviewRoleEnum.getEnumByValue(approval.getApproverType());
        vo.setApproverTypeText(roleEnum != null ? roleEnum.getText() : approval.getApproverType());
        return vo;
    }
}
