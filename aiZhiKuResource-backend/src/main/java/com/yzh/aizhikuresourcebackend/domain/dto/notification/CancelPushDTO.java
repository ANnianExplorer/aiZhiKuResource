package com.yzh.aizhikuresourcebackend.domain.dto.notification;

import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 撤回/取消通知推送参数（发给申请人）
 *
 * @author yzh
 * @since 2026/7/30
 */
@Data
@Accessors(chain = true) // 链式调用
public class CancelPushDTO implements Serializable {

    /** 接收者（申请人） */
    private Long receiverUserId;

    /** 资源标题 */
    private String resourceTitle;

    /** 资源类型 */
    private String resourceType;

    /** 资源ID */
    private Long resourceId;

    /** 工作流实例ID（幂等键） */
    private Long workflowInstanceId;

    private static final long serialVersionUID = 1L;
}