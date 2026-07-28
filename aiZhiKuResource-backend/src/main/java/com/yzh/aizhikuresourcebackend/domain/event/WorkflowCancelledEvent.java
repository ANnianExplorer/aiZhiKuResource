package com.yzh.aizhikuresourcebackend.domain.event;

import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

/**
 * 工作流取消事件
 *
 * @author yzh
 * @since 2026/7/28
 **/
@Getter
public class WorkflowCancelledEvent extends ApplicationEvent {
    private final WorkflowInstance instance;
    private final boolean approved;

    /**
     * 创建 一个新的  取消 / 撤销 工作流事件
     *
     * @param source   事件源
     * @param instance 工作流实例
     * @param approved 是否通过
     */
    public WorkflowCancelledEvent(Object source, WorkflowInstance instance, boolean approved) {
        super(source);
        this.instance = instance;
        this.approved = approved;
    }
}