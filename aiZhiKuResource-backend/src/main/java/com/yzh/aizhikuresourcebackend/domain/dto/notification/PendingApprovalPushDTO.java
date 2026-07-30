package com.yzh.aizhikuresourcebackend.domain.dto.notification;

import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 待审批提醒推送参数（发给审批人）
 *
 * @author yzh
 * @since 2026/7/30
 */
@Data
@Accessors(chain = true)
public class PendingApprovalPushDTO implements Serializable {

    /** 接收者（审批人） */
    private Long receiverUserId;

    /** 申请人名称 */
    private String applicantName;

    /** 资源标题 */
    private String resourceTitle;

    /** 资源类型 */
    private String resourceType;

    /** 当前审批步骤名称（如"团队管理员审核"） */
    private String stepName;

    /** 工作流实例ID（幂等键） */
    private Long workflowInstanceId;

    private static final long serialVersionUID = 1L;
}