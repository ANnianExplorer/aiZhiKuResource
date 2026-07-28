package com.yzh.aizhikuresourcebackend.domain.event;

import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowStep;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

/**
 * 工作流通知事件（通知审批人有待审任务）
 *
 * @author yzh
 * @since 2026/7/27
 */
@Getter
public class WorkflowNotifyEvent extends ApplicationEvent {
    private final WorkflowInstance instance;
    private final WorkflowStep step;       // 需要被通知的步骤

    /**
     * 创建 一个新的 工作流通知事件
     *
     * @param source   事件源
     * @param instance 工作流实例
     * @param step     需要被通知的步骤
     */
    public WorkflowNotifyEvent(Object source, WorkflowInstance instance, WorkflowStep step) {
        super(source);
        this.instance = instance;
        this.step = step;
    }
}