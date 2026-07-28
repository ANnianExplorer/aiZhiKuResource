package com.yzh.aizhikuresourcebackend.domain.vo.workflow;

import lombok.Data;

import java.io.Serializable;

/**
 * 工作流审批统计 VO
 *
 * @author yzh
 * @since 2026/7/28
 */
@Data
public class WorkflowStatsVO implements Serializable {

    private Long pending;
    private Long approved;
    private Long rejected;
    private Long canceled;

    private static final long serialVersionUID = 1L;
}
