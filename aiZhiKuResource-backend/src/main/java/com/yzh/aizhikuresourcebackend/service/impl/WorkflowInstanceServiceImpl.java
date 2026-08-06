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
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditDecision;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowInstanceQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.workflow.WorkflowMyListRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.*;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceRoleEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowInstanceStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkflowBizTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.WorkflowInstanceVO;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.WorkflowStatsVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.mapper.SpaceUserMapper;
import com.yzh.aizhikuresourcebackend.mapper.WorkflowInstanceMapper;
import com.yzh.aizhikuresourcebackend.service.*;
import com.yzh.aizhikuresourcebackend.utils.JsonUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 工作流实例 Service 实现
 * <p>
 * 职责：实例查询 / 分页列表 / 详情 + VO 批量组装。
 * 引擎操作（startAudit / approve / cancel）见 WorkflowService。
 *
 * @author yzh
 * @since 2026/7/27
 */
@Service
@Slf4j
public class WorkflowInstanceServiceImpl extends ServiceImpl<WorkflowInstanceMapper, WorkflowInstance>
        implements WorkflowInstanceService {

    @Resource
    private UserService userService;

    @Resource
    private SpaceService spaceService;

    @Resource
    private ResourceRouter resourceRouter;

    @Resource
    @Lazy
    private WorkflowApprovalService workflowApprovalService;

    @Resource
    @Lazy
    private WorkflowDefinitionService workflowDefinitionService;

    @Resource
    private SpaceUserMapper spaceUserMapper;

    @Resource
    private ResourceSpaceApplyService resourceSpaceApplyService;

    @Resource
    private AiAuditRecordService aiAuditRecordService;

    /**
     * 缓存用户所管理的空间ID
     */
    private final Cache<Long, List<Long>> managedSpaceIdsCache = Caffeine.newBuilder()
            .maximumSize(1000)
            .expireAfterWrite(24, TimeUnit.MINUTES)
            .build();

    // ═══════════════════════════════════════════════════════
    //  分页列表（含 VO 批量组装）
    // ═══════════════════════════════════════════════════════

    /**
     * 管理端工作流分页列表（VO 批量组装，参考 getVideoVOPage），按角色收敛可见范围：
     * - 系统管理员：不追加任何空间限制，可见全部实例；
     * - 非系统管理员（含空间管理员）：强制用其管理的空间 ID 集合覆盖 spaceId 过滤条件，
     *   忽略前端传入的 spaceId（防止越权指定别的空间 ID 查询）；未管理任何空间则直接返回空分页。
     * 详见 Z-plan/D-upgrade/audit 审查报告 §1.4。
     */
    @Override
    public Page<WorkflowInstanceVO> listForApprover(WorkflowInstanceQueryRequest request, Long approverId) {
        ThrowUtils.throwIf(approverId == null, ErrorCode.NO_AUTH_ERROR, "approverId 不能为空");
        User approver = userService.getById(approverId);
        ThrowUtils.throwIf(approver == null, ErrorCode.NO_AUTH_ERROR, "当前用户不存在");

        /**
         * 要在代码层面做 用户 的权限校验
         */
        if (!userService.isAdmin(approver)) {
            List<Long> managedSpaceIds = resolveManagedSpaceIds(approverId);
            if (managedSpaceIds.isEmpty()) {
                // 既不是系统管理员，也不管理任何空间，无权查看任何工作流实例
                return new Page<>(request.getCurrent(), request.getPageSize(), 0);
            }
            // 强制用后端解析出的空间集合覆盖前端传入的 spaceId，前端不可越权指定其它空间
            request.setSpaceId(null);
            QueryWrapper<WorkflowInstance> wrapper = getQueryWrapper(request);
            wrapper.in("spaceId", managedSpaceIds);
            Page<WorkflowInstance> page = page(new Page<>(request.getCurrent(), request.getPageSize()), wrapper);
            return fillVOPage(page, true, approverId);
        }

        // 是系统管理员，则获取所有空间下的工作流实例
        QueryWrapper<WorkflowInstance> wrapper = getQueryWrapper(request);
        Page<WorkflowInstance> page = page(new Page<>(request.getCurrent(), request.getPageSize()), wrapper);
        return fillVOPage(page, true, approverId);
    }

    /**
     * 查询指定用户在 space_user 表中担任 admin 角色的所有空间 ID
     */
    private List<Long> resolveManagedSpaceIds(Long userId) {
        return managedSpaceIdsCache.get(userId, id -> spaceUserMapper.selectList(
                        new LambdaQueryWrapper<SpaceUser>()
                                .eq(SpaceUser::getUserId, id)
                                .eq(SpaceUser::getSpaceRole, SpaceRoleEnum.ADMIN.getValue()))
                .stream().map(SpaceUser::getSpaceId).collect(Collectors.toList()));
    }

    /**
     * 用户端"我的申请"分页列表（VO 批量组装）
     */
    @Override
    public Page<WorkflowInstanceVO> listByUserApply(WorkflowMyListRequest request, Long userId) {
        LambdaQueryWrapper<WorkflowInstance> wrapper = getQueryWrapperForApplicant(request, userId);
        Page<WorkflowInstance> page = page(
                new Page<>(request.getCurrent(), request.getPageSize()), wrapper);
        // 用户端列表不展示空间名称（传 false）
        return fillVOPage(page, false, userId);
    }

    /**
     * 分页 VO 批量组装（核心方法，避免 N+1）
     * <p>
     * 固定 4 次 DB 查询（不随列表条数增加）：
     * 1. 批量查申请人 UserVO（1 次 IN）
     * 2. 批量查空间名称（needSpaceName=true 时 1 次 IN，管理端用）
     * 3. 批量查各类型资源标题/缩略图（按 bizType 分组，最多 3 次 IN）
     * 4. currentStepName 由 Caffeine 缓存解析，零 DB 查询
     */
    private Page<WorkflowInstanceVO> fillVOPage(Page<WorkflowInstance> page, boolean needSpaceName, Long userId) {
        // 0. 获取数据库记录
        List<WorkflowInstance> records = page.getRecords();
        if (CollectionUtils.isEmpty(records)) {
            return convertPage(page, Collections.emptyList());
        }

        // ⚠️ AI 预审信息仅系统管理员可见（2026-08-06 决策）：空间管理员/申请人一律不加载、
        // 不填充——避免 aiSuggestion/aiAuditSummary 经 objToVo 自动带出泄漏
        boolean aiVisible = isAdminViewer(userId);

        // 前置：resource_share 实例需要反查源资源信息
        // 新增：跨空间共享审批，走独立分支，不进入下面的资源类型 switch
        Map<Long, ResourceSpaceApply> shareApplyMap = resolveShareApplies(records);

        // 1. 批量查申请人
        Set<Long> applicantIds = records
                .stream()
                .map(WorkflowInstance::getApplicantId)
                .collect(Collectors.toSet());
        // 批量查用户信息
        Map<Long, UserVO> applicantMap =
                userService.listByIds(applicantIds)
                        .stream()
                        .collect(Collectors.toMap(User::getId, userService::getUserVO));

        // 2. 批量查空间名称（仅管理端）
        Map<Long, String> spaceNameMap = Collections.emptyMap();
        // 仅空间管理员和系统管理员才需要空间名称
        if (needSpaceName) {
            Set<Long> spaceIds = records.stream()
                    .map(WorkflowInstance::getSpaceId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            if (!spaceIds.isEmpty()) {
                spaceNameMap = spaceService.listByIds(spaceIds)
                        .stream()
                        .collect(Collectors.toMap(Space::getId, Space::getSpaceName));
            }
        }

        // 3. 批量查各类型资源信息（resourceTitle / resourceThumbnail）
        //    按 bizType 分组，避免跨表 JOIN，对齐 ResourceRouter 设计
        // todo 大量操作了数据库，需要优化，或者使用缓存
        Map<Long, ResourceInfo> resourceInfoMap = batchLoadResourceInfo(records);

        // 4. 批量查 工作流 定义 的步骤信息
        Set<Long> definitionIds = records.stream()
                .map(WorkflowInstance::getDefinitionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Object> definitionToConfigMap = workflowDefinitionService.listByIds(definitionIds)
                .stream()
                .collect(Collectors.toMap(WorkflowDefinition::getId, WorkflowDefinition::getConfig));

        Map<Long, List<WorkflowStep>> definitionToStepsMap = definitionToConfigMap
                .entrySet()
                .stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> JsonUtils.parseArray((String) entry.getValue(), WorkflowStep.class)
                ));

        // 4.5 批量查 AI 审核最新记录（aiVerdict / aiAvgConfidence，固定 1 次查询 + 内存归并）
        //     仅系统管理员可见（aiVisible=false 时为 emptyMap，组装处 map.get 天然跳过）
        Map<String, AiAuditRecord> latestAuditMap = aiVisible ? loadLatestAiAudits(records) : Collections.emptyMap();

        // 5. 组装 VO
        Map<Long, String> finalSpaceNameMap = spaceNameMap;

        // 6. 构建返回列表
        List<WorkflowInstanceVO> voList = records
                .stream()
                .map(instance -> {
                    WorkflowInstanceVO vo = WorkflowInstanceVO.objToVo(instance);
                    vo.setApplicant(applicantMap.getOrDefault(instance.getApplicantId(), null));
                    if (needSpaceName && instance.getSpaceId() != null) {
                        vo.setSpaceName(finalSpaceNameMap.getOrDefault(instance.getSpaceId(), null));
                    }
                    ResourceInfo info = resourceInfoMap.getOrDefault(instance.getBizId(), null);
                    if (info != null) {
                        vo.setResourceTitle(info.getTitle());
                        vo.setResourceThumbnail(info.getThumbnail());
                    }
                    // currentStepName 由 Caffeine 解析（Workflow 定义已缓存，零 DB 查询）
                    // 定义可能已被物理删除或查询异常，steps 为 null 时兜底为空列表，避免 NPE
                    List<WorkflowStep> steps = definitionToStepsMap.getOrDefault(
                            instance.getDefinitionId(), Collections.emptyList());
                    vo.setCurrentStepName(steps.stream()
                            .filter(step -> step.getStep().equals(instance.getCurrentStep()))
                            .findFirst()
                            .map(WorkflowStep::getName)
                            .orElse(null));
                    // AI 预审信息（aiSuggestion/aiAuditSummary/aiVerdict/aiAvgConfidence）仅系统管理员可见：
                    // 非管理员清掉 objToVo 自动带出的实例表 AI 列，aiVerdict/aiAvgConfidence 因 emptyMap 天然为 null
                    if (!aiVisible) {
                        vo.setAiSuggestion(null);
                        vo.setAiAuditSummary(null);
                    } else {
                        // aiAuditSummary 由 objToVo 从实例表复制；
                        // aiVerdict/aiAvgConfidence 从 ai_audit_record 最新记录填充（resource_share 实例查不到 → 不填）
                        AiAuditRecord latestAudit = latestAuditMap.get(instance.getBizType() + ":" + instance.getBizId());
                        if (latestAudit != null) {
                            vo.setAiVerdict(latestAudit.getFinalVerdict());
                            vo.setAiAvgConfidence(latestAudit.getAvgConfidence());
                        }
                    }
                    return vo;
                }).collect(Collectors.toList());

        return convertPage(page, voList);
    }

    /**
     * 当前查看者是否为系统管理员（AI 预审信息可见性判断，fillVOPage / getDetail 共用）
     */
    private boolean isAdminViewer(Long viewerId) {
        if (viewerId == null) {
            return false;
        }
        User viewer = userService.getById(viewerId);
        return viewer != null && userService.isAdmin(viewer);
    }

    /**
     * 批量查 AI 审核最新记录（aiVerdict / aiAvgConfidence 填充）
     * <p>
     * 对齐 fillVOPage 固定次数查询模式：一次查询该页 (bizType,bizId) 的全部审核记录，
     * 内存按 (bizType,bizId) 取 id 最大（雪花 ID 单调递增）的一条——与 findLatest 同策略。
     * resource_share 实例不触发 AI（跨空间共享决策），直接跳过。
     * <p>
     * ⚠️ 2026-08-06 实施偏差记录：计划 Task 15.5 Step 2 原为 XML LEFT JOIN + 窗口函数
     * （WorkflowInstanceMapper.xml:34-38 分页 SELECT），实际 XML 无分页 SELECT（分页走
     * MyBatis-Plus page()），动态条件在 getQueryWrapper 中，复制进 XML 会双份维护——
     * 改为本批量填充方案，结果语义等价，避免 SQL 双份。
     */
    private Map<String, AiAuditRecord> loadLatestAiAudits(List<WorkflowInstance> records) {
        Map<String, AiAuditRecord> result = new HashMap<>();
        // 按 bizType 分组收集 bizId（跳过 resource_share）
        Map<String, Set<Long>> typeIdMap = records.stream()
                .filter(r -> !WorkflowBizTypeEnum.RESOURCE_SHARE.getValue().equals(r.getBizType()))
                .collect(Collectors.groupingBy(WorkflowInstance::getBizType,
                        Collectors.mapping(WorkflowInstance::getBizId, Collectors.toSet())));
        if (typeIdMap.isEmpty()) {
            return result;
        }
        // 一次查询：((bizType=A AND bizId IN (...)) OR (bizType=B AND bizId IN (...)) ...)
        LambdaQueryWrapper<AiAuditRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(w -> {
            boolean first = true;
            for (Map.Entry<String, Set<Long>> e : typeIdMap.entrySet()) {
                if (first) {
                    w.eq(AiAuditRecord::getBizType, e.getKey()).in(AiAuditRecord::getBizId, e.getValue());
                    first = false;
                } else {
                    w.or().eq(AiAuditRecord::getBizType, e.getKey()).in(AiAuditRecord::getBizId, e.getValue());
                }
            }
        });
        // orderByDesc(id)：同 (bizType,bizId) 第一条即最新，putIfAbsent 取最新
        List<AiAuditRecord> audits = aiAuditRecordService.list(wrapper.orderByDesc(AiAuditRecord::getId));
        for (AiAuditRecord audit : audits) {
            result.putIfAbsent(audit.getBizType() + ":" + audit.getBizId(), audit);
        }
        return result;
    }

    /**
     * 获取工作流详情（含完整审批历史），用户端和管理端通用
     * <p>
     * 权限规则（见 Z-plan/D-upgrade/audit 审查报告 §1.5）：调用者必须满足以下条件之一，否则抛 NO_AUTH_ERROR：
     * - 是该实例的申请人本人；
     * - 是系统管理员；
     * - 是该实例所属空间的空间管理员。
     *
     * @param instanceId 工作流实例 ID
     * @param viewerId   当前调用者 ID（由 Controller 从 JWT 上下文注入，不信任前端传入）
     */
    @Override
    public WorkflowInstanceVO getDetail(Long instanceId, Long viewerId) {
        WorkflowInstance instance = getById(instanceId);
        ThrowUtils.throwIf(instance == null, ErrorCode.NOT_FOUND_ERROR, "工作流实例不存在");
        assertCanViewInstance(instance, viewerId);

        WorkflowInstanceVO vo = WorkflowInstanceVO.objToVo(instance);

        // 申请人信息
        User applicant = userService.getById(instance.getApplicantId());
        if (applicant != null) {
            vo.setApplicant(userService.getUserVO(applicant));
        }

        // 空间名称
        if (instance.getSpaceId() != null) {
            Space space = spaceService.getById(instance.getSpaceId());
            if (space != null) {
                vo.setSpaceName(space.getSpaceName());
            }
        }

        // 资源信息（resourceTitle / resourceThumbnail）
        // 先处理 resource_share 实例：将 bizType/bizId 还原为源资源类型/ID，否则 loadSingleResourceInfo 找不到
        if (WorkflowBizTypeEnum.RESOURCE_SHARE.getValue().equals(instance.getBizType())) {
            resolveShareApplies(Collections.singletonList(instance));
        }
        ResourceInfo info = loadSingleResourceInfo(instance);
        if (info != null) {
            vo.setResourceTitle(info.getTitle());
            vo.setResourceThumbnail(info.getThumbnail());
        }

        // 当前步骤名称
        // todo 太麻烦了，暂时先这样在代码中实现，后续看把 stepName 作为 字段放入 workflow_instance 表中，避免每次都去解析 config
        // 获取当前步骤名称
        WorkflowDefinition definition = workflowDefinitionService.getById(instance.getDefinitionId());
        List<WorkflowStep> steps = workflowDefinitionService.parseSteps(definition);
        vo.setCurrentStepName(steps.get(instance.getCurrentStep() - 1).getName()); // 获取当前步骤名称，减1是因为步骤索引从1开始

        // AI 预审信息（aiSuggestion/aiAuditSummary/aiVerdict/aiAvgConfidence）仅系统管理员可见
        // （2026-08-06 决策：空间管理员/申请人看不到 AI 预审结论）
        // aiAuditSummary/aiSuggestion 由 objToVo 自动带出（实例表自身列），非管理员显式清空；
        // aiVerdict/aiAvgConfidence 不在实例表 → 仅管理员复用 findLatest 填充（零 SQL 改动）
        // resource_share 实例 findLatest 返回 null（跨空间不触发 AI）→ 不填充，前端显示"未审核"
        if (!isAdminViewer(viewerId)) {
            vo.setAiSuggestion(null);
            vo.setAiAuditSummary(null);
        } else {
            AuditDecision latestAudit = aiAuditRecordService.findLatest(instance.getBizType(), instance.getBizId());
            if (latestAudit != null) {
                vo.setAiVerdict(latestAudit.getFinalVerdict());
                vo.setAiAvgConfidence(latestAudit.getConfidence() == null ? null
                        : BigDecimal.valueOf(latestAudit.getConfidence()));
            }
        }

        // 审批历史（委托 WorkflowApprovalService，内部批量查审批人）
        vo.setApprovalRecords(workflowApprovalService.listByInstanceId(instanceId));

        return vo;
    }

    // ═══════════════════════════════════════════════════════
    //  私有辅助方法
    // ═══════════════════════════════════════════════════════

    /**
     * 校验调用者是否有权查看该工作流实例详情，无权限抛 NO_AUTH_ERROR
     */
    private void assertCanViewInstance(WorkflowInstance instance, Long viewerId) {
        ThrowUtils.throwIf(viewerId == null, ErrorCode.NO_AUTH_ERROR, "viewerId 不能为空");

        // 申请人本人
        if (viewerId.equals(instance.getApplicantId())) {
            return;
        }
        User viewer = userService.getById(viewerId);
        ThrowUtils.throwIf(viewer == null, ErrorCode.NO_AUTH_ERROR, "当前用户不存在");

        // 系统管理员
        if (userService.isAdmin(viewer)) {
            return;
        }

        // 该实例所属空间的空间管理员
        Long spaceId = instance.getSpaceId();
        if (spaceId != null) {
            SpaceUser spaceUser = spaceUserMapper.selectOne(
                    new LambdaQueryWrapper<SpaceUser>()
                            .eq(SpaceUser::getSpaceId, spaceId)
                            .eq(SpaceUser::getUserId, viewerId)
                            .eq(SpaceUser::getSpaceRole, SpaceRoleEnum.ADMIN.getValue()));
            if (spaceUser != null) {
                return;
            }
        }

        throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权查看该工作流实例");
    }

    /**
     * 按 bizType 分组批量查资源标题和缩略图，返回 bizId → [title, thumbnailUrl]
     * 每种 bizType 对应一次 IN 查询（最多 3 次），不做跨表 JOIN
     */
    private Map<Long, ResourceInfo> batchLoadResourceInfo(List<WorkflowInstance> records) {
        Map<Long, ResourceInfo> result = new ConcurrentHashMap<>();
        Map<String, Set<Long>> typeToIds = records.stream()
                .collect(Collectors.groupingBy(WorkflowInstance::getBizType,
                        Collectors.mapping(WorkflowInstance::getBizId, Collectors.toSet())));

        // 其实就可以通过 ResourceRouter 来获取资源信息，但为了避免跨表 JOIN，这里按 bizType 分组查询
        // 怎么避免循环查数据库
        // 各 bizType 查询互不依赖，并行执行：`ResourceRouter` 加了缓存后大部分请求零 DB 查询，但各 `bizType` 之间仍可并行执行以进一步减少延迟
        List<CompletableFuture<Void>> futures = new ArrayList<>(); // 存放异步任务
        for (Map.Entry<String, Set<Long>> entry : typeToIds.entrySet()) {
            futures.add(CompletableFuture.runAsync(() -> {
                Map<Long, ResourceInfo> batch = resourceRouter.getResourceInfoBatch(
                        entry.getKey(), entry.getValue());
                result.putAll(batch);
            }));
        }

        // 等待所有任务完成
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        return result;
    }

    /**
     * 查询单个实例的资源信息（用于详情接口）
     */
    private ResourceInfo loadSingleResourceInfo(WorkflowInstance instance) {
        // 复用批量方法，传单条列表
        Map<Long, ResourceInfo> map = batchLoadResourceInfo(Collections.singletonList(instance));
        return map.get(instance.getBizId());
    }

    /**
     * 将 Page<WorkflowInstance> 转换为 Page<WorkflowInstanceVO>（保留分页元数据）
     */
    private Page<WorkflowInstanceVO> convertPage(Page<WorkflowInstance> source, List<WorkflowInstanceVO> voList) {
        Page<WorkflowInstanceVO> result = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        result.setRecords(voList);
        return result;
    }

    // ═══════════════════════════════════════════════════════
    //  查询条件构建
    // ═══════════════════════════════════════════════════════

    /**
     * 管理端查询条件构建（对齐 VideoService.getQueryWrapper 模式）
     */
    @Override
    public QueryWrapper<WorkflowInstance> getQueryWrapper(WorkflowInstanceQueryRequest request) {
        QueryWrapper<WorkflowInstance> queryWrapper = new QueryWrapper<>();

        Long id = request.getId();
        String targetType = request.getTargetType();
        Long targetId = request.getTargetId();
        Long applicantId = request.getApplicantId();
        Long spaceId = request.getSpaceId();
        String spaceScope = request.getSpaceScope();
        String status = request.getStatus();
        Long definitionId = request.getDefinitionId();
        String searchText = request.getSearchText();
        Date startTime = request.getStartTime();
        Date endTime = request.getEndTime();
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();

        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjectUtil.isNotEmpty(targetId), "bizId", targetId);
        queryWrapper.eq(StrUtil.isNotBlank(targetType), "bizType", targetType);
        queryWrapper.eq(ObjectUtil.isNotEmpty(definitionId), "definitionId", definitionId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(applicantId), "applicantId", applicantId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(spaceId), "spaceId", spaceId);
        // 公共/非公共空间范围过滤：仅系统管理员场景下前端会传该字段；
        // 空间管理员分支在 listForApprover 里会强制 spaceId IN (managedSpaceIds)，managedSpaceIds 恒非空间外资源，spaceScope 传了也不影响结果。
        if ("public".equals(spaceScope)) {
            queryWrapper.isNull("spaceId");
        } else if ("space".equals(spaceScope)) {
            queryWrapper.isNotNull("spaceId");
        }
        queryWrapper.eq(StrUtil.isNotBlank(status), "status", status);
        queryWrapper.ge(ObjUtil.isNotEmpty(startTime), "updateTime", startTime);
        queryWrapper.lt(ObjUtil.isNotEmpty(endTime), "updateTime", endTime);
        // 模糊查询
        if (StrUtil.isNotBlank(searchText)) {
            queryWrapper.and(wrapper -> wrapper.like("aiSuggestion", searchText)
                    .or().like("aiAuditSummary", searchText));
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
     * 用户端"我的申请"查询条件构建
     * applicantId 必须由 Controller 从 JWT 注入，此处做非空断言。
     */
    @Override
    public LambdaQueryWrapper<WorkflowInstance> getQueryWrapperForApplicant(
            WorkflowMyListRequest request, Long applicantId) {
        ThrowUtils.throwIf(applicantId == null, ErrorCode.NO_AUTH_ERROR, "applicantId 不能为空");

        LambdaQueryWrapper<WorkflowInstance> wrapper = new LambdaQueryWrapper<>();
        // 强制限定当前用户，防止越权查询
        wrapper.eq(WorkflowInstance::getApplicantId, applicantId);

        if (StrUtil.isNotBlank(request.getBizType())) {
            wrapper.eq(WorkflowInstance::getBizType, request.getBizType());
        }

        String queryType = request.getQueryType();
        // queryType 为空/未传 = "全部" Tab，不追加任何状态过滤；
        // 非空但无法解析为已知枚举值时，才视为非法参数拒绝请求（而不是返回 null 让调用方 page(page, null) 触发 NPE）。
        if (StrUtil.isNotBlank(queryType)) {
            WorkFlowInstanceStatusEnum statusEnum = WorkFlowInstanceStatusEnum.getEnumByValue(queryType);
            ThrowUtils.throwIf(statusEnum == null, ErrorCode.PARAMS_ERROR, "未知的查询类型: " + queryType);
            switch (statusEnum) {
                case PENDING -> wrapper.eq(WorkflowInstance::getStatus, WorkFlowInstanceStatusEnum.PENDING.getValue())
                        .eq(WorkflowInstance::getCurrentStep, 1);
                case APPROVED -> wrapper.eq(WorkflowInstance::getStatus, WorkFlowInstanceStatusEnum.APPROVED.getValue());
                case REJECTED -> wrapper.eq(WorkflowInstance::getStatus, WorkFlowInstanceStatusEnum.REJECTED.getValue());
                case CANCELED ->
                        wrapper.eq(WorkflowInstance::getStatus, WorkFlowInstanceStatusEnum.CANCELED.getValue());
            }
        }
        wrapper.orderByDesc(WorkflowInstance::getCreateTime);
        return wrapper;
    }

    // ═══════════════════════════════════════════════════════
    //  统计
    // ═══════════════════════════════════════════════════════

    /**
     * 获取统计信息（管理端，系统管理员可查看所有，空间管理员仅可查看自己管理空间的）
     * @param viewerId 登录用户id
     * @param spaceId 空间id
     * @return 统计信息
     */
    @Override
    public WorkflowStatsVO getStats(Long viewerId, Long spaceId) {
        // 1. 校验用户
        ThrowUtils.throwIf(viewerId == null, ErrorCode.NO_AUTH_ERROR, "viewerId 不能为空");
        User viewer = userService.getById(viewerId);
        ThrowUtils.throwIf(viewer == null, ErrorCode.NO_AUTH_ERROR, "当前用户不存在");

        // 2. 获取统计信息
        QueryWrapper<WorkflowInstance> wrapper = new QueryWrapper<>();
        wrapper.select("status", "count(*) as cnt").groupBy("status");

        // 仅管理员可查看所有，空间管理员仅可查看自己管理空间的，非管理员无权查看
        if (spaceId != null) {
            // 明确指定了空间上下文（空间审批页发起的请求）：
            // 无论系统角色是什么，只统计这一个空间；但要校验有没有权限看这个空间
            boolean isSpaceAdmin = resolveManagedSpaceIds(viewerId).contains(spaceId);
            ThrowUtils.throwIf(!isSpaceAdmin && !userService.isAdmin(viewer), ErrorCode.NO_AUTH_ERROR, "无权查看该空间的审批统计");
            wrapper.eq("spaceId", spaceId);
        } else if (!userService.isAdmin(viewer)) {
            // 未指定空间上下文（系统管理页），非系统管理员按其管理的空间合集统计
            List<Long> managedSpaceIds = resolveManagedSpaceIds(viewerId);
            if (managedSpaceIds.isEmpty()) {
                return emptyStats();
            }
            wrapper.in("spaceId", managedSpaceIds);
        }

        // 3. 执行查询并统计结果
        List<Map<String, Object>> rows = listMaps(wrapper);
        WorkflowStatsVO stats = emptyStats();
        for (Map<String, Object> row : rows) {
            String status = (String) row.get("status");
            Long cnt = ((Number) row.get("cnt")).longValue();
            WorkFlowInstanceStatusEnum statusEnum = WorkFlowInstanceStatusEnum.getEnumByValue(status);
            if (statusEnum != null) {
                switch (statusEnum) {
                    case PENDING -> stats.setPending(cnt);
                    case APPROVED -> stats.setApproved(cnt);
                    case REJECTED -> stats.setRejected(cnt);
                    case CANCELED -> stats.setCanceled(cnt);
                    default -> {
                        log.warn("未知审核状态: {}", status);
                    }
                }
            }
        }
        return stats;
    }

    /**
     * 获取统计数据 默认值 0
     */
    private WorkflowStatsVO emptyStats() {
        WorkflowStatsVO stats = new WorkflowStatsVO();
        stats.setPending(0L);
        stats.setApproved(0L);
        stats.setRejected(0L);
        stats.setCanceled(0L);
        return stats;
    }

    /**
     * 批量反查 resource_share 类型实例的源资源信息，并注入到 records 中
     * 不入表，只临时设置 bizType/bizId 字段供后续 batchLoadResourceInfo 使用
     */
    private Map<Long, ResourceSpaceApply> resolveShareApplies(List<WorkflowInstance> records) {
        List<WorkflowInstance> shareInstances = records.stream()
                .filter(r -> WorkflowBizTypeEnum.RESOURCE_SHARE.getValue().equals(r.getBizType()))
                .toList();
        if (shareInstances.isEmpty()) return Collections.emptyMap();

        Set<Long> applyIds = shareInstances.stream()
                .map(WorkflowInstance::getBizId)
                .collect(Collectors.toSet());
        Map<Long, ResourceSpaceApply> applyMap = resourceSpaceApplyService.listByIds(applyIds)
                .stream()
                .collect(Collectors.toMap(ResourceSpaceApply::getId, a -> a));

        // 临时替换 bizType/bizId 为源资源类型/ID（仅本次查询用，不落库）
        for (WorkflowInstance r : shareInstances) {
            ResourceSpaceApply apply = applyMap.get(r.getBizId());
            if (apply != null) {
                r.setBizType(apply.getBizType());  // picture / document / video
                r.setBizId(apply.getBizId());      // 源资源 ID
            }
        }
        return applyMap;
    }
}
