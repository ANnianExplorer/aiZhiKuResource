package com.yzh.aizhikuresourcebackend.domain.event;

import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowStep;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

/**
 * 工作流步骤推进事件（中间步骤通过，进入下一步）
 *
 * @author yzh
 * @since 2026/7/27
 */
@Getter
public class WorkflowStepAdvancedEvent extends ApplicationEvent {
    private final WorkflowInstance instance;
    private final WorkflowStep nextStep;   // 即将开始的新步骤

    /**
     * 创建 一个新的 工作流步骤推进事件
     *
     * @param source   事件源
     * @param instance 工作流实例
     * @param nextStep 即将开始 的 新步骤
     */
    public WorkflowStepAdvancedEvent(Object source, WorkflowInstance instance, WorkflowStep nextStep) {
        super(source);
        this.instance = instance;
        this.nextStep = nextStep;
    }
}