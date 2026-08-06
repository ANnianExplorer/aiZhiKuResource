package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.AiAuditRecordVO;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.AiAuditStatsVO;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditAgentResult;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditContext;
import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditDecision;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.AiAuditRecordQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.AiAuditRecord;

import java.util.List;

/**
 * @author yzh
 * @description 针对表【ai_audit_record(AI 审核主记录)】的数据库操作Service
 * @createDate 2026-08-05 13:06:14
 */
public interface AiAuditRecordService extends IService<AiAuditRecord> {

    /**
     * 保存一次审核（主记录 + Agent 明细），幂等：同 (bizType,bizId,phase) 已存在则跳过
     *
     * @param context  上下文
     * @param results  子任务结果（3 子 Agent）
     * @param decision 决策结果
     * @param status   主记录状态：completed（正常路径）/ failed（异常兜底）
     */
    void saveAudit(AuditContext context, List<AuditAgentResult> results, AuditDecision decision, String status);

    /**
     * 查询某资源的最近一次 AI 审核（管理端用）
     *
     * @param targetType 资源类型（picture/document/video，表列 bizType）
     * @param targetId   资源 ID（表列 bizId）
     */
    AuditDecision findLatest(String targetType, Long targetId);

    /**
     * 按资源查全部 AI 审核主记录（新→旧，VO 含 riskPoints 反序列化，无明细）
     * <p>
     * ⚠️ 2026-08-06 修订：原返回实体 List&lt;AiAuditRecord&gt;——实体 riskPoints 为 Object 存
     * JSON 字符串，Jackson 直接序列化会输出带转义引号的字符串而非数组；改为 VO 保证前端拿到数组。
     *
     * @param targetType 资源类型（picture/document/video，表列 bizType）
     * @param targetId   资源 ID（表列 bizId）
     * @return AI 审核主记录 VO 列表
     */
    List<AiAuditRecordVO> listByResource(String targetType, Long targetId);

    /**
     * 主记录 + Agent 明细聚合（Task 16 明细展开用）
     *
     * @param recordId 主记录ID
     * @return 主记录 + Agent 明细
     */
    AiAuditRecordVO getDetail(Long recordId);

    /**
     * 管理端查询条件构建（对齐 WorkflowInstanceServiceImpl.getQueryWrapper 模式）
     *
     * @param request 查询请求
     * @return 查询条件
     */
    QueryWrapper<AiAuditRecord> getQueryWrapper(AiAuditRecordQueryRequest request);

    /**
     * 管理端分页查询 AI 审核主记录（新→旧，VO 不带 Agent 明细，明细走 getDetail）
     *
     * @param request 查询请求（含分页参数）
     * @return 分页结果
     */
    Page<AiAuditRecordVO> listByPage(AiAuditRecordQueryRequest request);

    /**
     * 管理端统计（Task 17：每日 verdict 分布 + 置信度分桶 + 各 Agent 拦截率）
     *
     * @param days 统计窗口天数（1~90，Controller 已校验）
     * @return 统计 VO
     */
    AiAuditStatsVO getStats(int days);

}
