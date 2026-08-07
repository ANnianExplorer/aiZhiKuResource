package com.yzh.aizhikuresourcebackend.domain.dto.ai;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 管理端 Layer 0 内容安全违规日志分页查询请求
 * POST /admin/contentViolation/page
 *
 * <p>所有过滤字段均为可选项（null/空 = 不限制）。值域：
 * <ul>
 *     <li>targetType：picture / document / video（对应表列 targetType）</li>
 *     <li>scanType：image / video_cover / video_frame（IMS 扫描类型）</li>
 *     <li>riskLevel：review / block（IMS 建议严重度，对齐 ContentSafetyConstant）</li>
 *     <li>handledAction：soft_delete / quarantine / notify_only（对齐 ContentViolationActionEnum）</li>
 *     <li>restored：true=仅已恢复记录 / false=仅未恢复记录（null=全部）</li>
 * </ul>
 * <p>排序白名单仅 createTime / updateTime（对齐 SortFieldsConstant）。
 *
 * @author yzh
 * @since 2026/8/7
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ContentViolationLogQueryRequest extends PageRequest implements Serializable {

    /**
     * 日志主键（精确匹配）
     */
    private Long id;

    /**
     * 资源类型过滤（null = 全部）：picture / document / video
     */
    private String targetType;

    /**
     * 资源 ID 过滤（null = 全部）
     */
    private Long targetId;

    /**
     * 资源属主用户 ID 过滤（null = 全部）
     */
    private Long userId;

    /**
     * IMS 扫描类型过滤（null = 全部）：image / video_cover / video_frame
     */
    private String scanType;

    /**
     * 风险等级过滤（null = 全部）：review / block
     */
    private String riskLevel;

    /**
     * 处置动作过滤（null = 全部）：soft_delete / quarantine / notify_only
     */
    private String handledAction;

    /**
     * 恢复状态过滤（null = 全部）：true=已恢复 / false=未恢复
     * 依据 restoredAt 是否为空判断（未恢复 = restoredAt IS NULL）
     */
    private Boolean restored;

    /**
     * 复核申请状态过滤（null = 全部）：pending / approved / rejected
     * ⚠️ 2026-08-07 用户端"我的违规"页筛选用——EXISTS 子查询关联 content_violation_appeal 最新申请
     */
    private String appealStatus;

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
