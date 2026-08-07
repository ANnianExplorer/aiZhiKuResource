package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.ai.audit.AuditDecisionService;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditAgentResult;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditContext;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditDecision;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.AiAuditRecordQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.AiAuditAgentResult;
import com.yzh.aizhikuresourcebackend.domain.entity.AiAuditRecord;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditFinalVerdictEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.AiAuditSuggestionEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.AiAuditRecordVO;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.AiAuditStatsVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.AiAuditRecordMapper;
import com.yzh.aizhikuresourcebackend.service.AiAuditAgentResultService;
import com.yzh.aizhikuresourcebackend.service.AiAuditRecordService;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【ai_audit_record(AI 审核主记录)】的数据库操作Service实现
 * @createDate 2026-08-05 13:06:14
 */
@Service
@Slf4j
public class AiAuditRecordServiceImpl extends ServiceImpl<AiAuditRecordMapper, AiAuditRecord> implements AiAuditRecordService {

    // 决策 Agent 固定明细行名（子表 agentName 约定含 decision）
    private static final String DECISION_AGENT_NAME = "decision";

    // failed = 异常兜底记录（子 Agent 全挂时落库，见 AuditDecisionService.escalateOnError）
    private static final String STATUS_FAILED = "failed";

    @Resource
    private AiAuditAgentResultService aiAuditAgentResultService;

    @Resource
    private SpaceService spaceService;

    /**
     * 保存一次审核（主记录 + Agent 明细），幂等：同 (bizType,bizId,phase) 已存在则跳过
     *
     * @param context  上下文
     * @param results  子任务结果（3 子 Agent，决策 Agent 不在此列表）
     * @param decision 决策结果
     * @param status   主记录状态：completed（正常路径）/ failed（escalateOnError 异常兜底）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveAudit(AuditContext context, List<AuditAgentResult> results, AuditDecision decision, String status) {
        // 幂等：share_apply 路径有 workflowInstanceId（每次申请一个实例 → 每次申请一条审核记录，历史完整）；
        // upload 等无实例路径退回 (bizType, bizId, auditPhase) 幂等（现状）。
        // 主防线是 MultiAgentAuditOrchestrator 入口的 Redisson 锁（aiZhiKu:ai:audit:lock:{type}:{id}），这里是兜底。
        AiAuditRecord existing = lambdaQuery()
                .select(AiAuditRecord::getId, AiAuditRecord::getStatus)
                .eq(AiAuditRecord::getBizType, context.getBizType())
                .eq(AiAuditRecord::getBizId, context.getBizId())
                .eq(context.getWorkflowInstanceId() != null,
                        AiAuditRecord::getWorkflowInstanceId, context.getWorkflowInstanceId())
                .eq(context.getWorkflowInstanceId() == null,
                        AiAuditRecord::getAuditPhase, context.getAuditPhase())
                .last("LIMIT 1")
                .one();
        // ⚠️ 2026-08-07 修复：failed 是异常兜底记录（子 Agent 全挂），不占幂等位——
        // 同实例失败后重试的成功审核应覆盖 failed。failed 允许删旧重建。
        if (existing != null && !STATUS_FAILED.equals(existing.getStatus())) {
            log.info("[aiAudit] 重复审核记录已存在，跳过持久化: bizType={}, bizId={}, phase={}, instanceId={}",
                    context.getBizType(), context.getBizId(), context.getAuditPhase(), context.getWorkflowInstanceId());
            return;
        }
        if (existing != null) {
            // failed 占坑：删除旧记录及明细，落库本次成功结果（同幂等键只留最新）
            aiAuditAgentResultService.remove(new QueryWrapper<AiAuditAgentResult>()
                    .eq("recordId", existing.getId()));
            this.removeById(existing.getId());
            log.info("[aiAudit] 覆盖失败兜底记录: id={}, bizType={}, bizId={}, phase={}",
                    existing.getId(), context.getBizType(), context.getBizId(), context.getAuditPhase());
        }

        // 1. 主记录（一行 = 一次审核）
        AiAuditRecord record = new AiAuditRecord();
        record.setBizType(context.getBizType());
        record.setBizId(context.getBizId());
        record.setSpaceId(context.getSpaceId());
        record.setUserId(context.getUserId());
        record.setAuditPhase(context.getAuditPhase());
        record.setWorkflowInstanceId(context.getWorkflowInstanceId());
        record.setFinalVerdict(decision.getFinalVerdict());
        record.setAvgConfidence(avgConfidence(results));   // 子 Agent 均值，决策 Agent 不参与
        record.setRiskPoints(decision.getRiskPoints() == null ? null : JSONUtil.toJsonStr(decision.getRiskPoints()));
        record.setAiSummary(AuditDecisionService.buildAiSummary(decision, results));  // 与回填 workflow 的摘要一致
        record.setStatus(status);
        boolean save = this.save(record);
        ThrowUtils.throwIf(!save, ErrorCode.SYSTEM_ERROR, "保存审核记录失败");

        // 2. 明细：3 子 Agent 各一行 + 决策 Agent 一行
        List<AiAuditAgentResult> details = new ArrayList<>(results.size() + 1);
        for (AuditAgentResult r : results) {
            details.add(buildDetail(record.getId(), r.getAgentName(), r.getSuggestion(), r.getScore(),
                    r.getConfidence(), r.getReason(), r.getMetadata(), r.isFailed() ? 1 : 0));
        }
        // 决策行 suggestion 按最终裁决映射（子表字段 VARCHAR(10) 放不下 auto_approve）：
        // auto_approve→pass / auto_reject→block / escalate→review
        details.add(buildDetail(record.getId(), DECISION_AGENT_NAME,
                mapVerdictToSuggestion(decision.getFinalVerdict()), null, decision.getConfidence(),
                decision.getReason(), decision.getRiskPoints() == null ? null : JSONUtil.toJsonStr(decision.getRiskPoints()), 0));
        aiAuditAgentResultService.saveBatch(details);
        log.info("[aiAudit] 审核记录已持久化: bizType={}, bizId={}, phase={}, verdict={}, detailRows={}",
                context.getBizType(), context.getBizId(), context.getAuditPhase(),
                decision.getFinalVerdict(), details.size());
    }

    /**
     * 查询某资源的最近一次 AI 审核（管理端用）
     *
     * @param targetType 资源类型（表列 bizType）
     * @param targetId   资源 ID（表列 bizId）
     */
    @Override
    public AuditDecision findLatest(String targetType, Long targetId) {
        AiAuditRecord record = lambdaQuery()
                .eq(AiAuditRecord::getBizType, targetType)
                .eq(AiAuditRecord::getBizId, targetId)
                .orderByDesc(AiAuditRecord::getId)   // ASSIGN_ID 雪花 ID 单调递增，比 createTime 可靠
                .last("LIMIT 1")
                .one();
        if (record == null) {
            return null;
        }
        AuditDecision decision = new AuditDecision();
        decision.setFinalVerdict(record.getFinalVerdict());
        decision.setConfidence(record.getAvgConfidence() == null ? null : record.getAvgConfidence().doubleValue());
        decision.setReason(record.getAiSummary());
        if (record.getRiskPoints() != null) {
            decision.setRiskPoints(JSONUtil.toList(record.getRiskPoints().toString(), String.class));
        }
        return decision;
    }

    /**
     * 按资源查全部 AI 审核主记录（新→旧，VO 含 riskPoints 反序列化，无明细）
     *
     * @param targetType 业务类型
     * @param targetId   业务ID
     */
    @Override
    public List<AiAuditRecordVO> listByResource(String targetType, Long targetId) {
        // 兜底校验（Controller 已用 DTO @Valid 校验非空，此处防未来调用方绕过）
        ThrowUtils.throwIf(StrUtil.isBlank(targetType) || targetId == null,
                ErrorCode.PARAMS_ERROR, "targetType 和 targetId 不能为空");
        validateTargetType(targetType);
        List<AiAuditRecordVO> voList = lambdaQuery()
                .eq(AiAuditRecord::getBizType, targetType)
                .eq(AiAuditRecord::getBizId, targetId)
                .orderByDesc(AiAuditRecord::getId)   // ASSIGN_ID 雪花 ID 单调递增，比 createTime 可靠（对齐 findLatest）
                .list()
                .stream()
                .map(AiAuditRecordVO::objToVo)
                .collect(Collectors.toList());
        fillSpaceNames(voList);
        return voList;
    }

    /**
     * 主记录 + Agent 明细聚合（Task 16 明细展开用）
     *
     * @param recordId 主记录ID
     * @return 主记录 + Agent 明细
     */
    @Override
    public AiAuditRecordVO getDetail(Long recordId) {
        AiAuditRecord record = getById(recordId);
        ThrowUtils.throwIf(record == null, ErrorCode.NOT_FOUND_ERROR, "审核记录不存在");
        AiAuditRecordVO vo = AiAuditRecordVO.objToVo(record);
        // 空间归属：单个查询填充（对齐 getDetail 单查模式）
        if (record.getSpaceId() != null) {
            Space space = spaceService.getById(record.getSpaceId());
            vo.setSpaceName(space == null ? null : space.getSpaceName());
        }
        // 明细：3 子 Agent + decision 行（决策行 agentName='decision'），按 agentName 排序
        vo.setDetails(aiAuditAgentResultService.lambdaQuery()
                .eq(AiAuditAgentResult::getRecordId, recordId)
                .orderByAsc(AiAuditAgentResult::getAgentName)
                .list());
        return vo;
    }

    /**
     * 管理端查询条件构建（对齐 WorkflowInstanceServiceImpl.getQueryWrapper 模式）
     */
    @Override
    public QueryWrapper<AiAuditRecord> getQueryWrapper(AiAuditRecordQueryRequest request) {
        QueryWrapper<AiAuditRecord> queryWrapper = new QueryWrapper<>();

        Long id = request.getId();
        String targetType = request.getTargetType();
        Long targetId = request.getTargetId();
        Long spaceId = request.getSpaceId();
        Long userId = request.getUserId();
        String auditPhase = request.getAuditPhase();
        String finalVerdict = request.getFinalVerdict();
        String status = request.getStatus();
        String spaceScope = request.getSpaceScope();
        String searchText = request.getSearchText();
        Date startTime = request.getStartTime();
        Date endTime = request.getEndTime();
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();

        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjectUtil.isNotEmpty(targetId), "bizId", targetId);
        queryWrapper.eq(StrUtil.isNotBlank(targetType), "bizType", targetType);
        queryWrapper.eq(ObjectUtil.isNotEmpty(spaceId), "spaceId", spaceId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(userId), "userId", userId);
        queryWrapper.eq(StrUtil.isNotBlank(auditPhase), "auditPhase", auditPhase);
        queryWrapper.eq(StrUtil.isNotBlank(finalVerdict), "finalVerdict", finalVerdict);
        queryWrapper.eq(StrUtil.isNotBlank(status), "status", status);
        // 公共/空间范围过滤：公共库资源 spaceId 为 NULL
        if ("public".equals(spaceScope)) {
            queryWrapper.isNull("spaceId");
        } else if ("space".equals(spaceScope)) {
            queryWrapper.isNotNull("spaceId");
        }
        queryWrapper.ge(ObjUtil.isNotEmpty(startTime), "createTime", startTime);
        queryWrapper.lt(ObjUtil.isNotEmpty(endTime), "createTime", endTime);
        // 模糊查询：AI 预审报告全文
        if (StrUtil.isNotBlank(searchText)) {
            queryWrapper.and(wrapper -> wrapper.like("aiSummary", searchText));
        }

        // 排序（白名单校验，借鉴 Category 的排序模式）
        if (StrUtil.isNotBlank(sortField)) {
            ThrowUtils.throwIf(
                    !SortFieldsConstant.AI_AUDIT_RECORD__ALLOWED_SORT_FIELDS.contains(sortField),
                    ErrorCode.PARAMS_ERROR, "非法排序字段"
            );
            queryWrapper.orderBy(StrUtil.isNotBlank(sortField), "ascend".equals(sortOrder), sortField);
        } else {
            // 兜底 createTime 降序：MySQL LIMIT 无 ORDER BY 不保证顺序，翻页可能重复/跳行（分页稳定性）
            queryWrapper.orderByDesc("createTime");
        }
        return queryWrapper;
    }

    /**
     * 管理端分页查询 AI 审核主记录（新→旧，VO 不带 Agent 明细，明细走 getDetail）
     *
     * @param request 查询条件
     * @return 分页结果
     */
    @Override
    public Page<AiAuditRecordVO> listByPage(AiAuditRecordQueryRequest request) {
        QueryWrapper<AiAuditRecord> wrapper = getQueryWrapper(request);
        // 列表列裁剪：aiSummary(TEXT 预审报告全文)/riskPoints(JSON) 大字段只留详情接口，
        // 避免 100 行 × 全文 → 200KB+ 响应体（WHERE aiSummary LIKE 不受 SELECT 裁剪影响）
        wrapper.select("id", "bizType", "bizId", "spaceId", "userId", "auditPhase",
                "finalVerdict", "avgConfidence", "status", "createTime");
        Page<AiAuditRecord> page = page(new Page<>(request.getCurrent(), request.getPageSize()), wrapper);
        Page<AiAuditRecordVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        List<AiAuditRecordVO> voList = page.getRecords().stream().map(AiAuditRecordVO::objToVo).collect(Collectors.toList());
        fillSpaceNames(voList);   // 空间归属：1 次 IN 查询批量填充（对齐 fillVOPage 模式）
        voPage.setRecords(voList);
        return voPage;
    }

    /**
     * 批量填充空间名称（spaceName，null = 公共库）
     * <p>
     * 对齐 WorkflowInstanceServiceImpl.fillVOPage 的空间名批量查询模式：
     * 收集非空 spaceId → 1 次 IN 查询 → Map 填充；公共库记录（spaceId=null）保持 null。
     */
    private void fillSpaceNames(List<AiAuditRecordVO> voList) {
        if (CollectionUtils.isEmpty(voList)) {
            return;
        }
        Set<Long> spaceIds = voList.stream()
                .map(AiAuditRecordVO::getSpaceId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (spaceIds.isEmpty()) {
            return;
        }
        Map<Long, String> spaceNameMap = spaceService.listByIds(spaceIds)
                .stream()
                .collect(Collectors.toMap(Space::getId, Space::getSpaceName));
        for (AiAuditRecordVO vo : voList) {
            if (vo.getSpaceId() != null) {
                vo.setSpaceName(spaceNameMap.get(vo.getSpaceId()));
            }
        }
    }

    /**
     * targetType 合法性校验（空 + 枚举值域，表列 bizType），getQueryWrapper / listByResource 共用
     */
    private void validateTargetType(String targetType) {
        ThrowUtils.throwIf(StrUtil.isBlank(targetType) || ResourceTypeEnum.getByValue(targetType) == null,
                ErrorCode.PARAMS_ERROR, "未知的 targetType: " + targetType);
    }

    /**
     * 管理端统计（Task 17）：每日 verdict 分布 + 置信度分桶 + 各 Agent 拦截率
     */
    @Override
    public AiAuditStatsVO getStats(int days) {
        AiAuditStatsVO vo = new AiAuditStatsVO();
        vo.setDailyStats(this.baseMapper.selectDailyStats(days));
        vo.setAgentStats(this.baseMapper.selectAgentStats(days));
        return vo;
    }

    /**
     * 子 Agent 置信度均值（决策 Agent 不参与）；无有效值返回 null
     */
    private BigDecimal avgConfidence(List<AuditAgentResult> results) {
        if (results == null || results.isEmpty()) {
            return null;
        }
        double sum = 0;
        int n = 0;
        for (AuditAgentResult r : results) {
            if (r.getConfidence() != null) {
                sum += r.getConfidence();
                n++;
            }
        }
        if (n == 0) {
            return null;
        }
        return BigDecimal.valueOf(sum / n).setScale(3, RoundingMode.HALF_UP);
    }

    /**
     * 构建明细行
     *
     * @param failed 1=Agent 降级兜底结果（超时/异常/解析失败），0=真实 LLM 结论
     */
    private AiAuditAgentResult buildDetail(Long recordId, String agentName, String suggestion, Double score,
                                           Double confidence, String reason, String metadata, Integer failed) {
        AiAuditAgentResult detail = new AiAuditAgentResult();
        detail.setRecordId(recordId);
        detail.setAgentName(agentName);
        detail.setSuggestion(suggestion);
        detail.setScore(score == null ? null : BigDecimal.valueOf(score).setScale(3, RoundingMode.HALF_UP));
        detail.setConfidence(confidence == null ? null : BigDecimal.valueOf(confidence).setScale(3, RoundingMode.HALF_UP));
        detail.setReason(reason);
        detail.setMetadata(metadata);
        detail.setFailed(failed);
        return detail;
    }

    /**
     * 将最终判断映射为子表的建议值
     * finalVerdict → 子表 suggestion 取值（auto_approve→pass / auto_reject→block / escalate→review）
     */
    private String mapVerdictToSuggestion(String finalVerdict) {
        if (AiAuditFinalVerdictEnum.AUTO_APPROVE.getValue().equals(finalVerdict)) {
            return AiAuditSuggestionEnum.PASS.getValue();
        }
        if (AiAuditFinalVerdictEnum.AUTO_REJECT.getValue().equals(finalVerdict)) {
            return AiAuditSuggestionEnum.BLOCK.getValue();
        }
        return AiAuditSuggestionEnum.REVIEW.getValue();
    }
}
