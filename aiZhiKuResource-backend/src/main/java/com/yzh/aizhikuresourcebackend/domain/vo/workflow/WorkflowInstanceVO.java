package com.yzh.aizhikuresourcebackend.domain.vo.workflow;

import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowInstanceStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * 工作流实例 VO
 * <p>
 * 用途：
 * - 管理端待审列表（listPendingForApprover）
 * - 用户端"我的申请"列表（listByApplicant）
 * - 工作流实例详情页（含 approvalRecords）
 * <p>
 * 设计原则：
 * - 只暴露前端展示需要的字段，内部实现细节（prevVisibility/definitionId）不出现
 * - 基础字段由 BeanUtils.copyProperties 自动填充
 * - 富化字段由 Service 层批量预加载后手动填入（对齐 getVideoVOPage 优化模式）
 *
 * @author yzh
 * @since 2026/7/27
 */
@Data
public class WorkflowInstanceVO implements Serializable {

    // ════════════════════════════════════════
    // 基础字段（BeanUtils.copyProperties 自动填充）
    // ════════════════════════════════════════

    private Long id;

    /**
     * 资源类型：picture / document / video
     */
    private String bizType;

    /**
     * 资源主键 ID
     */
    private Long bizId;

    /**
     * 申请人用户 ID（保留原始 ID，对齐 PictureVO.userId 惯例）
     */
    private Long applicantId;

    /**
     * 所属空间 ID
     * null = 公共库资源（由系统管理员审批）
     * 非 null = 团队空间资源（第一步由空间管理员审批）
     */
    private Long spaceId;

    /**
     * 当前待审步骤序号（从 1 开始；approved/rejected 后值为最后步骤序号）
     */
    private Integer currentStep;

    /**
     * 工作流状态原始值
     * pending / approved / rejected / canceled
     * 注意：枚举值为 "canceled"（WorkFlowInstanceStatusEnum.CANCELED.getValue()）
     */
    private String status;

    /**
     * AI 审核最终建议（实例表自身列，由 updateAiSummary 在裁决路径回填，格式"AI 自动通过/拒绝: ..."）
     * 仅系统管理员可见（非管理员由 Service 层清空）；null = 未触发 AI 审核
     */
    private String aiSuggestion;

    /**
     * AI 预审报告全文（实例表自身列，objToVo 自动复制）
     * 前端"未审核"判断与明细展开依赖；resource_share 实例恒 null 属预期
     */
    private String aiAuditSummary;

    /**
     * AI 最终裁决（ai_audit_record 最新记录，Task 15.5 补充）
     * auto_approve / auto_reject / escalate；null = 未触发 AI 审核（resource_share 实例恒 null 属预期）
     * 列表接口由 fillVOPage 批量填充，详情接口由 findLatest 填充
     */
    private String aiVerdict;

    /**
     * AI 平均置信度（0~1，failed 记录为 null）
     * 与 aiVerdict 同源：ai_audit_record.avgConfidence
     */
    private BigDecimal aiAvgConfidence;

    /**
     * 申请时间
     */
    private Date createTime;

    /**
     * 最近一次状态变更时间
     */
    private Date updateTime;

    // ════════════════════════════════════════
    // 富化字段（objToVo 时为 null，Service 层批量预加载后填入）
    // ════════════════════════════════════════

    /**
     * status 中文标签，objToVo 时通过 WorkFlowInstanceStatusEnum 自动填充
     * 待审核 / 已通过 / 已拒绝 / 已取消
     */
    private String statusText;

    /**
     * 当前步骤名称，Service 层从 Caffeine 缓存解析 WorkflowDefinition.config 后填入
     * 例："团队管理员审核"、"系统管理员终审"
     */
    private String currentStepName;

    /**
     * 资源标题（Picture → name，Document → title，Video → title）
     * Service 层按 bizType 批量 IN 查询后填入
     */
    private String resourceTitle;

    /**
     * 资源缩略图 URL（已经过 FileAccessService.resolveAccessUrl 处理，可直接用）
     * Picture/Video → thumbnailUrl，Document → null
     */
    private String resourceThumbnail;

    /**
     * 申请人用户信息（对齐 PictureVO.user 命名惯例，含 userName/userAvatar 等）
     * Service 层批量 IN 查询 User 表后填入
     */
    private UserVO applicant;

    /**
     * 所属空间名称（null = 公共库或未填充）
     * Service 层批量 IN 查询 Space 表后填入
     */
    private String spaceName;

    /**
     * 审批历史列表
     * 列表接口：保持 null（避免数据量放大）
     * 详情接口：完整加载，含每条记录的 approver（UserVO）
     */
    private List<WorkflowApprovalVO> approvalRecords;

    private static final long serialVersionUID = 1L;

    /**
     * 实体 → VO 基础字段转换（对齐 PictureVO.objToVo 命名）
     * <p>
     * 以下字段需 Service 层在调用后额外填充：
     * statusText / currentStepName / resourceTitle / resourceThumbnail
     * applicant / spaceName / approvalRecords
     */
    public static WorkflowInstanceVO objToVo(WorkflowInstance instance) {
        if (instance == null) return null;
        WorkflowInstanceVO vo = new WorkflowInstanceVO();
        BeanUtils.copyProperties(instance, vo);
        // status 中文标签（复用枚举，不写魔法值）
        WorkFlowInstanceStatusEnum statusEnum = WorkFlowInstanceStatusEnum.getEnumByValue(instance.getStatus());
        vo.setStatusText(statusEnum != null ? statusEnum.getText() : instance.getStatus());
        return vo;
    }
}
