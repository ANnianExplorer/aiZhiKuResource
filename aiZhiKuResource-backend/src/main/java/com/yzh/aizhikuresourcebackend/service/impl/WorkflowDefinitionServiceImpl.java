package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowDefinitionQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowDefinitionUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowDefinition;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowStep;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowReviewTypeEnum;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.WorkflowDefinitionMapper;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.WorkflowDefinitionService;
import com.yzh.aizhikuresourcebackend.utils.JsonUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 工作流定义 Service 实现
 *
 * @author yzh
 * @since 2026/7/27
 */
@Service
public class WorkflowDefinitionServiceImpl extends ServiceImpl<WorkflowDefinitionMapper, WorkflowDefinition> implements WorkflowDefinitionService {

    /**
     * Caffeine 本地缓存：工作流定义极少变更，24h TTL，最多 20 条（两种类型 + 冗余）
     */
    private final Cache<String, WorkflowDefinition> definitionCache = Caffeine.newBuilder()
            .maximumSize(20)
            .expireAfterWrite(24, TimeUnit.HOURS)
            .build();

    @Resource
    private SpaceService spaceService;

    /**
     * 根据 ID 查询
     *
     * @param id ID
     * @return 工作流定义
     */
    @Override
    public WorkflowDefinition getDefinitionById(Long id) {
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMS_ERROR, "工作流定义 ID 不能为空");
        WorkflowDefinition workflowDefinition = this.getById(id);
        ThrowUtils.throwIf(workflowDefinition == null, ErrorCode.NOT_FOUND_ERROR, "工作流定义不存在");
        return workflowDefinition;
    }

    /**
     * 更新工作流定义
     *
     * @param request 更新请求
     */
    @Override
    public void updateDefinition(WorkflowDefinitionUpdateRequest request) {
        ThrowUtils.throwIf(request == null || request.getId() == null, ErrorCode.PARAMS_ERROR, "工作流定义不能为空");
        WorkflowDefinition existingDefinition = this.getById(request.getId());
        ThrowUtils.throwIf(existingDefinition == null, ErrorCode.NOT_FOUND_ERROR, "工作流定义不存在");

        // type 唯一性业务层前置校验，避免直接命中 DB uk_type 抛出不友好的异常
        if (StrUtil.isNotBlank(request.getType()) && !request.getType().equals(existingDefinition.getType())) {
            WorkflowDefinition duplicated = this.getOne(new LambdaQueryWrapper<WorkflowDefinition>()
                    .eq(WorkflowDefinition::getType, request.getType())
                    .ne(WorkflowDefinition::getId, request.getId())
                    .last("LIMIT 1"));
            ThrowUtils.throwIf(duplicated != null, ErrorCode.PARAMS_ERROR, "该工作流类型已存在，不能重复");
        }

        // 更新字段
        existingDefinition.setName(request.getName());
        existingDefinition.setType(request.getType());
        existingDefinition.setDescription(request.getDescription());

        // 配置字段 config 是JSON 字符串，需要解析
        List<WorkflowStep> config = request.getConfig();
        if (config != null) {
            String configJson = JsonUtils.toJson(config);
            existingDefinition.setConfig(configJson);
        }

        // 更新数据库
        boolean b = this.updateById(existingDefinition);
        ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "更新工作流定义失败");

        // 失效缓存
        evictCache(existingDefinition.getType());
    }

    /**
     * 获取所有工作流定义
     *
     * @return 工作流定义列表
     */
    @Override
        public Page<WorkflowDefinition> listDefinitions(WorkflowDefinitionQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "查询请求不能为空");
        QueryWrapper<WorkflowDefinition> queryWrapper = getQueryWrapper(request);
        return this.page(new Page<>(request.getCurrent(), request.getPageSize()), queryWrapper);
    }

    /**
     * 构建查询条件
     */
    private QueryWrapper<WorkflowDefinition> getQueryWrapper(WorkflowDefinitionQueryRequest request) {
        QueryWrapper<WorkflowDefinition> queryWrapper = new QueryWrapper<>();
        if (request == null) {
            return queryWrapper;
        }
        Long id = request.getId();
        String type = request.getType();
        String searchText = request.getSearchText();
        Date startTime = request.getStartTime();
        Date endTime = request.getEndTime();
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();

        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(StrUtil.isNotBlank(type), "type", type);
        queryWrapper.ge(ObjUtil.isNotEmpty(startTime), "updateTime", startTime);
        queryWrapper.lt(ObjUtil.isNotEmpty(endTime), "updateTime", endTime);

        // 模糊查询
        if (StrUtil.isNotBlank(searchText)) {
            queryWrapper.and(wrapper -> wrapper.like("title", searchText)
                    .or().like("description", searchText));
        }
        // 排序
        // 动态排序（借鉴 Category 的排序模式）
        if (StrUtil.isNotBlank(sortField)) {
            ThrowUtils.throwIf(
                    !SortFieldsConstant.WORKFLOW__ALLOWED_SORT_FIELDS.contains(sortField),
                    ErrorCode.PARAMS_ERROR, "非法排序字段"
            );
            queryWrapper.orderBy(StrUtil.isNotBlank(sortField), "ascend".equals(sortOrder), sortField);
        }
        return queryWrapper;
    }

    /**
     * 更新工作流定义状态（启用/禁用）
     *
     * @param id     工作流定义 ID
     * @param status 状态（1=启用，0=禁用）
     */
    @Override
    public void updateDefinitionStatus(Long id, Integer status) {
        ThrowUtils.throwIf(id == null || status == null, ErrorCode.PARAMS_ERROR, "参数不能为空");
        WorkflowDefinition existingDefinition = this.getById(id);
        ThrowUtils.throwIf(existingDefinition == null, ErrorCode.NOT_FOUND_ERROR, "工作流定义不存在");
        existingDefinition.setStatus(status);
        boolean b = this.updateById(existingDefinition);
        ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "更新工作流定义状态失败");
        evictCache(existingDefinition.getType());
    }

    /**
     * 根据工作流类型获取定义（Caffeine 缓存，24h TTL）
     * 缓存 key = type
     *
     * @param type WorkFlowReviewTypeEnum.getValue()，如 "direct_admin_review"
     * @return WorkflowDefinition，不存在或已禁用时返回 null
     */
    @Override
    public WorkflowDefinition getByType(String type) {
        return definitionCache.get(type, key ->
                getBaseMapper().selectOne(new LambdaQueryWrapper<WorkflowDefinition>()
                        .eq(WorkflowDefinition::getType, key)
                        .eq(WorkflowDefinition::getStatus, 1)
                        .last("LIMIT 1")));
    }

    /**
     * 根据空间 ID 获取定义
     *
     * @param spaceId 空间 ID
     * @return WorkflowDefinition
     */
    @Override
    public String resolveWorkflowTypeBySpace(Long spaceId) {
        if (spaceId == null) return WorkFlowReviewTypeEnum.DIRECT_ADMIN_REVIEW.getValue();
        Space space = spaceService.getById(spaceId);
        if (space != null && Objects.equals(space.getSpaceType(), SpaceTypeEnum.TEAM.getValue())) {
            return WorkFlowReviewTypeEnum.TEAM_SHARED_REVIEW.getValue();
        }
        return WorkFlowReviewTypeEnum.DIRECT_ADMIN_REVIEW.getValue();
    }

    /**
     * 解析步骤
     *
     * @param definition 工作流定义
     * @return 步骤列表
     */
    @Override
    public List<WorkflowStep> parseSteps(WorkflowDefinition definition) {
        return JsonUtils.parseArray((String) definition.getConfig(), WorkflowStep.class);
    }

    /**
     * 管理端修改工作流定义后手动失效缓存
     *
     * @param type 工作流类型
     */
    @Override
    public void evictCache(String type) {
        definitionCache.invalidate(type);
    }
}
