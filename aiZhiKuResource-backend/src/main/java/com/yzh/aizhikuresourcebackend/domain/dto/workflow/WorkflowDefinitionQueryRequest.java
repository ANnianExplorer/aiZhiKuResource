package com.yzh.aizhikuresourcebackend.domain.dto.workflow;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 工作流定义查询请求
 *
 * @author yzh
 * @since 2026/7/27
 **/
@Data
@EqualsAndHashCode(callSuper = true)
public class WorkflowDefinitionQueryRequest extends PageRequest implements Serializable {
    /**
     * id
     */
    private Long id;

    private String type;

    private String searchText;

    private Date startTime;

    private Date endTime;

    private static final long serialVersionUID = 1L;
}
