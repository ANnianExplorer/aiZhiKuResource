package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.vo.ai.AiAuditStatsVO;
import com.yzh.aizhikuresourcebackend.domain.entity.AiAuditRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
* @author yzh
* @description 针对表【ai_audit_record(AI 审核主记录)】的数据库操作Mapper
* @createDate 2026-08-05 13:06:14
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.AiAuditRecord
*/
@Mapper
public interface AiAuditRecordMapper extends BaseMapper<AiAuditRecord> {

    /**
     * 每日 verdict 分布 + 置信度分桶（⚠️ camelCase 列名；failed 记录的 avgConfidence 为 NULL，AVG/SUM 自动忽略）
     *
     * @param days 统计窗口天数（createTime > NOW() - INTERVAL days DAY）
     */
    @Select("""
            SELECT DATE(createTime) AS day,
                   finalVerdict,
                   COUNT(*) AS cnt,
                   AVG(avgConfidence) AS avgConf,
                   SUM(CASE WHEN avgConfidence >= 0.9 THEN 1 ELSE 0 END) AS highConfCnt,
                   SUM(CASE WHEN avgConfidence >= 0.7 AND avgConfidence < 0.9 THEN 1 ELSE 0 END) AS midConfCnt,
                   SUM(CASE WHEN avgConfidence < 0.7 THEN 1 ELSE 0 END) AS lowConfCnt
            FROM ai_audit_record
            WHERE createTime > DATE_SUB(NOW(), INTERVAL #{days} DAY)
            GROUP BY DATE(createTime), finalVerdict
            ORDER BY day DESC
            """)
    List<AiAuditStatsVO.DailyStat> selectDailyStats(@Param("days") int days);

    /**
     * 各 Agent 拦截率（含 decision 行；⚠️ camelCase：agentName / recordId）
     *
     * @param days 统计窗口天数
     */
    @Select("""
            SELECT r.agentName AS agentName,
                   r.suggestion AS suggestion,
                   COUNT(*) AS cnt
            FROM ai_audit_agent_result r
            JOIN ai_audit_record m ON m.id = r.recordId
            WHERE m.createTime > DATE_SUB(NOW(), INTERVAL #{days} DAY)
            GROUP BY r.agentName, r.suggestion
            """)
    List<AiAuditStatsVO.AgentStat> selectAgentStats(@Param("days") int days);
}
