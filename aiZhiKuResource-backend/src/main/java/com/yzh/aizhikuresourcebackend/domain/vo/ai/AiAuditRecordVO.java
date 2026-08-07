package com.yzh.aizhikuresourcebackend.domain.vo.ai;

import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.domain.entity.AiAuditAgentResult;
import com.yzh.aizhikuresourcebackend.domain.entity.AiAuditRecord;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * AI 预审主记录 VO （主记录 + 明细聚合）
 *
 * @author yzh
 * @since 2026/8/6
 */
@Data
public class AiAuditRecordVO implements Serializable {
    /**
     * 主记录  ID
     */
    private Long id;

    /**
     * 资源类型
     */
    private String bizType;        // picture/document/video

    /**
     * 资源 ID
     */
    private Long bizId;

    /**
     * 空间 ID
     */
    private Long spaceId;          // 公共库为 null

    /**
     * 空间名称（富化字段，Service 层批量填充；null = 公共库）
     * 管理端列表/详情展示空间归属用（对齐 WorkflowInstanceVO.spaceName 模式）
     */
    private String spaceName;

    /**
     * 用户 ID
     */
    private Long userId;

    /**
     * 预审阶段
     */
    private String auditPhase;     // 对齐 AiAuditPhaseEnum：upload/share_apply/report_recheck

    /**
     * finalVerdict 最终判断结果
     */
    private String finalVerdict;   // auto_approve/auto_reject/escalate

    /**
     * 置信度均值
     */
    private BigDecimal avgConfidence;  // 子 Agent 均值，failed 记录为 null

    /**
     * 风险点列表
     */
    private List<String> riskPoints;   // ⚠️ 实体存 JSON 字符串（Object），VO 用 JSONUtil.toList 反序列化（复用 findLatest 模式）

    /**
     * AI 预审报告全文
     */
    private String aiSummary;      // AI 预审报告全文

    /**
     * 主记录状态
     */
    private String status;         // completed/failed

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 子任务结果明细
     */
    private List<AiAuditAgentResult> details;  // getDetail 才有；list 接口为 null

    /**
     * 实体 → VO 基础字段转换（对齐 DocumentVO.objToVo 模式）
     * <p>
     * BeanUtils.copyProperties 按同名同类型拷贝：
     * riskPoints（实体 Object / VO List）与 details（实体无此字段）类型不匹配自动跳过，
     * 需手动处理。列表接口列裁剪后 riskPoints 为 null，此处一并兜底。
     */
    public static AiAuditRecordVO objToVo(AiAuditRecord record) {
        if (record == null) {
            return null;
        }
        AiAuditRecordVO vo = new AiAuditRecordVO();
        BeanUtils.copyProperties(record, vo);
        // riskPoints：实体存 JSON 字符串（Object），VO 用 JSONUtil 反序列化（复用 findLatest 模式）
        vo.setRiskPoints(record.getRiskPoints() == null ? null
                : JSONUtil.toList(record.getRiskPoints().toString(), String.class));
        return vo;
    }

    private final static long serialVersionUID = 1L;
}