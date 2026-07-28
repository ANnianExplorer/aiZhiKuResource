package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowDefinitionQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowDefinitionUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowDefinition;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowStep;

import java.util.List;

/**
 * 工作流定义 Service
 * <p>
 * 职责：
 * - 工作流定义的 CRUD（继承 IService）
 * - 带 Caffeine 缓存的定义查询（getByType / resolveBySpaceId）
 * - 定义 config 解析（parseSteps）
 * - 缓存失效（evictCache）
 *
 * @author yzh
 * @since 2026/7/27
 */
public interface WorkflowDefinitionService extends IService<WorkflowDefinition> {

    // ============ CRUD ============
    WorkflowDefinition getDefinitionById(Long id);

    // 目前系统是写死了两个工作流定义，所以不提供新增/删除接口，只有更新接口
    void updateDefinition(WorkflowDefinitionUpdateRequest definition);

    // 查询列表
    Page<WorkflowDefinition> listDefinitions(WorkflowDefinitionQueryRequest request);

    // 更新状态（启用/禁用）
    void updateDefinitionStatus(Long id, Integer status);

    /**
     * 根据工作流类型获取定义（Caffeine 缓存，24h TTL）
     * 查询条件：type = ? AND status = 1（启用）
     *
     * @param type WorkFlowReviewTypeEnum.getValue()，如 "direct_admin_review"
     * @return WorkflowDefinition，不存在或已禁用时返回 null
     */
    WorkflowDefinition getByType(String type);

    /**
     * 根据空间 ID 解析应使用的工作流定义
     * <p>
     * 规则：
     * spaceId = null（公共库资源）→ direct_admin_review
     * spaceId 对应 TEAM 类型空间  → team_shared_review
     * spaceId 对应 PRIVATE 空间   → direct_admin_review
     *
     * @param spaceId 空间 ID（null = 公共库）
     * @return 工作流类型（WorkFlowReviewTypeEnum.getValue()），如 "direct_admin_review"
     */
    String resolveWorkflowTypeBySpace(Long spaceId);

    /**
     * 解析工作流定义的步骤配置
     * 将 definition.config（JSON 数组字符串）反序列化为 WorkflowStep 列表
     *
     * @param definition 工作流定义
     * @return 步骤列表（按 step 升序）
     */
    List<WorkflowStep> parseSteps(WorkflowDefinition definition);

    /**
     * 手动失效指定类型的缓存（管理端更新工作流定义后调用）
     *
     * @param type WorkFlowReviewTypeEnum.getValue()
     */
    void evictCache(String type);
}
