package com.yzh.aizhikuresourcebackend.domain.dto.notification;

import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 审核结果推送参数（终审通过/拒绝）
 *
 * @author yzh
 * @since 2026/7/30
 */
@Data
@Accessors(chain = true)
public class AuditResultPushDTO implements Serializable {

    /** 接收者（申请人） */
    private Long receiverUserId;

    /** 资源标题 */
    private String resourceTitle;

    /** 资源类型（picture / document / video） */
    private String resourceType;

    /** 资源ID */
    private Long resourceId;

    /** true=通过, false=拒绝 */
    private boolean approved;

    /** 拒绝原因（拒绝时传入，通过时为 null） */
    private String rejectReason;

    /** 工作流实例ID（幂等键） */
    private Long workflowInstanceId;

    private static final long serialVersionUID = 1L;
}