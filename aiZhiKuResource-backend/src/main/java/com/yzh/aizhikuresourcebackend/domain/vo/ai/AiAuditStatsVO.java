package com.yzh.aizhikuresourcebackend.domain.vo.ai;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * AI 审核统计 VO（Task 17 观测统计面板）
 *
 * <p>两条统计查询分别映射到 {@link #dailyStats}（每日 verdict 分布 + 置信度分桶）
 * 和 {@link #agentStats}（各 Agent 拦截率，含 decision 行）。
 * ⚠️ 查询列均为 camelCase（createTime/finalVerdict/avgConfidence/agentName/recordId）。
 *
 * @author yzh
 * @since 2026/8/6
 */
@Data
public class AiAuditStatsVO implements Serializable {

    /**
     * 每日 verdict 分布 + 置信度分桶（按天 × finalVerdict 一行）
     */
    private List<DailyStat> dailyStats;

    /**
     * 各 Agent 拦截统计（content_safety/semantic/meta_info/decision，按 suggestion 分列）
     */
    private List<AgentStat> agentStats;

    /**
     * 单日单裁决的统计行
     */
    @Data
    public static class DailyStat implements Serializable {
        /**
         * 统计日（0 点）
         */
        private Date day;

        /**
         * 最终裁决：auto_approve / auto_reject / escalate
         */
        private String finalVerdict;

        /**
         * 当日该裁决数量
         */
        private Long cnt;

        /**
         * 当日该裁决平均置信度（failed 记录为 NULL，AVG 自动忽略）
         */
        private BigDecimal avgConf;

        /**
         * 高置信度（>= 0.9）
         */
        private Long highConfCnt;

        /**
         * 中置信度（0.7 ~ 0.9）
         */
        private Long midConfCnt;

        /**
         * 低置信度（< 0.7）
         */
        private Long lowConfCnt;
    }

    /**
     * 单 Agent 单建议的拦截统计行
     */
    @Data
    public static class AgentStat implements Serializable {
        /**
         * Agent 名称：content_safety / semantic / meta_info / decision
         */
        private String agentName;

        /**
         * 建议：pass / review / block（decision 行按最终裁决映射）
         */
        private String suggestion;

        /**
         * 计数
         */
        private Long cnt;
    }

    private static final long serialVersionUID = 1L;
}
