package com.yzh.aizhikuresourcebackend.domain.dto.ai;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 管理端 AI 审核记录分页查询请求
 * POST /admin/ai-audit/list/page
 *
 * <p>所有过滤字段均为可选项（null/空 = 不限制）。值域：
 * <ul>
 *     <li>targetType：picture / document / video（对应表列 bizType）</li>
 *     <li>auditPhase：upload / share_apply / report_recheck（对齐 AiAuditPhaseEnum）</li>
 *     <li>finalVerdict：auto_approve / auto_reject / escalate（对齐 AiAuditFinalVerdictEnum）</li>
 *     <li>status：completed / failed</li>
 * </ul>
 * <p>参数命名对齐 WorkflowInstanceQueryRequest（targetType/targetId）。
 *
 * @author yzh
 * @since 2026/8/6
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AiAuditRecordQueryRequest extends PageRequest implements Serializable {

    /**
     * 主记录 ID
     */
    private Long id;

    /**
     * 资源类型过滤（null = 全部）
     * picture / document / video（对应表列 bizType）
     */
    private String targetType;

    /**
     * 资源 ID 过滤（null = 全部，对应表列 bizId）
     */
    private Long targetId;

    /**
     * 空间 ID 过滤（null = 全部）
     * 公共库资源的 spaceId 为 NULL，查公共库资源请用 spaceScope = "public"
     */
    private Long spaceId;

    /**
     * 资源属主用户 ID 过滤（null = 全部）
     */
    private Long userId;

    /**
     * 预审阶段过滤（null = 全部）
     * upload / share_apply / report_recheck
     */
    private String auditPhase;

    /**
     * 最终裁决过滤（null = 全部）
     * auto_approve / auto_reject / escalate
     */
    private String finalVerdict;

    /**
     * 主记录状态过滤（null = 全部）
     * completed / failed
     */
    private String status;

    /**
     * 空间范围过滤（null/空 = 不限制）
     * "public"（仅公共库，spaceId IS NULL）/ "space"（仅空间内资源，spaceId IS NOT NULL）
     */
    private String spaceScope;

    /**
     * 模糊查询（AI 预审报告全文 aiSummary）
     */
    private String searchText;

    /**
     * 创建时间起点（含）
     */
    private Date startTime;

    /**
     * 创建时间终点（不含）
     */
    private Date endTime;

    private static final long serialVersionUID = 1L;
}
