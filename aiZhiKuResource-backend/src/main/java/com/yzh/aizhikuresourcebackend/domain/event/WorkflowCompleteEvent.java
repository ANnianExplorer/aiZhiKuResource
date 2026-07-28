package com.yzh.aizhikuresourcebackend.domain.event;

import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

/**
 * 工作流完成事件（最后一步通过 或 任一步骤拒绝）──
 *
 * @author yzh
 * @since 2026/7/27
 **/
@Getter
public class WorkflowCompleteEvent extends ApplicationEvent {
    private final WorkflowInstance instance;
    private final boolean approved;

    /**
     * 创建 一个新的 完成工作流事件
     *
     * @param source   事件源
     * @param instance 工作流实例
     * @param approved 是否通过
     */
    public WorkflowCompleteEvent(Object source, WorkflowInstance instance, boolean approved) {
        super(source);
        this.instance = instance;
        this.approved = approved;
    }
}