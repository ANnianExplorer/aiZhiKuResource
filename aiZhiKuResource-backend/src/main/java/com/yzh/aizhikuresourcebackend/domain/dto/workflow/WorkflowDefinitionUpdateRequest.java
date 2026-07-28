package com.yzh.aizhikuresourcebackend.domain.dto.workflow;

import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowStep;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 工作流定义更新请求
 *
 * @author yzh
 * @since 2026/7/27
 **/
@Data
public class WorkflowDefinitionUpdateRequest implements Serializable {

    /**
     * id
     */
    private Long id;

    /**
     * 名称
     */
    private String name;

    /**
     * 类型
     */
    private String type;

    /**
     * 描述
     */
    private String description;

    /**
     * 配置
     */
    private List<WorkflowStep> config;

    private static final long serialVersionUID = 1L;
}
