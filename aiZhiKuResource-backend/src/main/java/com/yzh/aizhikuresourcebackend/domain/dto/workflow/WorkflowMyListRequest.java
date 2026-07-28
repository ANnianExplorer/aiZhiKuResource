package com.yzh.aizhikuresourcebackend.domain.dto.workflow;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 用户端"我的申请"列表查询请求
 * POST /workflow/my/list
 *
 * <p>前端 Tab 与 queryType 的对应关系：
 * <pre>
 *   Tab "全部"         → queryType = null（或不传）
 *   Tab "待审核"       → queryType = "pending"
 *                         后端: status=pending AND currentStep=1（第一步尚未通过）
 *   Tab "审核中"       → queryType = "in_progress"
 *                         后端: status=pending AND currentStep>1（已有步骤通过，等待后续步骤）
 *   Tab "审批完成"     → queryType = "finished"
 *                         后端: status IN ('approved','rejected')
 *   Tab "已撤回"       → queryType = "canceled"
 *                         后端: status = 'canceled'
 * </pre>
 *
 * @author yzh
 * @since 2026/7/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class WorkflowMyListRequest extends PageRequest implements Serializable {

    /**
     * 查询分类（Tab 标识，后端在 getQueryWrapper 中转化为具体 SQL 条件）
     * <p>
     * 允许值：null（全部） / pending / in_progress / finished / canceled
     * <p>
     * - pending     → status='pending' AND currentStep=1
     * - in_progress → status='pending' AND currentStep>1
     * - finished    → status IN ('approved','rejected')
     * - canceled    → status='canceled'
     */
    private String queryType;

    /**
     * 资源类型过滤（null = 全部）
     * picture / document / video
     */
    private String bizType;

    private static final long serialVersionUID = 1L;
}
