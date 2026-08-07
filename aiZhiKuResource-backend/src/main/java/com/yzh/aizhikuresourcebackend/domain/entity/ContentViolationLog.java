package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * Layer 0 内容安全违规日志
 * @TableName content_violation_log
 */
@TableName(value ="content_violation_log")
@Data
public class ContentViolationLog implements Serializable {
    /**
     * 主键
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * picture / document / video
     */
    private String targetType;

    /**
     * 资源 ID
     */
    private Long targetId;

    /**
     * 资源所有者用户 ID
     */
    private Long userId;

    /**
     * 资源所属空间 ID（null = 公共库，2026-08-07 扩表：资源列跳转管理页切私有空间 tab 用）
     */
    private Long spaceId;

    /**
     * image / video_cover / video_frame
     */
    private String scanType;

    /**
     * review / block
     */
    private String riskLevel;

    /**
     * ["porn", "polity"]
     */
    private Object riskLabels;

    /**
     * IMS 子标签明细（如 WomenSexyLeg，2026-08-07 扩表：判定原因细节）
     */
    private String subLabel;

    /**
     * IMS 置信度 0~1（如 0.9，2026-08-07 扩表：判定原因细节）
     */
    private Double score;

    /**
     * IMS 调用 request_id（对账用）
     */
    private String imsRequestId;

    /**
     * soft_delete / quarantine / notify_only
     */
    private String handledAction;

    /**
     * 处置时间
     */
    private Date handledAt;

    /**
     * Layer 2 复核状态（review 级专用，2026-08-07 消费端）：
     * pending 待复核 / processing 复核中 / done 已复核；null = 非 review 级
     */
    private String recheckStatus;

    /**
     * 护回操作人 ID（管理员）
     */
    private Long restoredBy;

    /**
     * 护回时间
     */
    private Date restoredAt;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 逻辑删除
     */
    @TableLogic
    private Integer isDelete;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}