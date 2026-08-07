package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 违规复核申请（用户对 IMS/AI 误判申请人工复核，管理端处理）
 *
 * <p>语义约定：
 * <ul>
 *     <li>一个违规资源同一时间最多一个 pending 申请（Service 层校验，防刷屏）</li>
 *     <li>approved 时复用违规日志恢复链路（restoreResource）；rejected 后允许用户再次申请</li>
 *     <li>表列名驼峰（map-underscore-to-camel-case=false，全项目约定）</li>
 * </ul>
 *
 * @TableName content_violation_appeal
 */
@TableName(value = "content_violation_appeal")
@Data
public class ContentViolationAppeal implements Serializable {

    /**
     * 主键
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 申请人（资源属主）用户 ID
     */
    private Long userId;

    /**
     * picture / document / video
     */
    private String targetType;

    /**
     * 资源 ID
     */
    private Long targetId;

    /**
     * 关联违规日志 ID（content_violation_log.id，精确到判定记录）
     *
     * <p>⚠️ 2026-08-07 用户反馈改进：申请/处理/详情均按此精确关联，不按 targetType+targetId 猜"最新一条"——
     * 同一资源多次违规（恢复后再违规）时按日志 ID 不会匹配错。
     */
    private Long violationLogId;

    /**
     * 资源所属空间 ID（null = 公共库）
     */
    private Long spaceId;

    /**
     * 申请理由（用户填写，≤500）
     */
    private String reason;

    /**
     * pending 复核中 / approved 已同意恢复 / rejected 已驳回
     */
    private String status;

    /**
     * ⚠️ DB 生成列（GENERATED ALWAYS AS）：status=pending 时 = targetType-targetId，否则 NULL
     * 唯一索引 uk_pending 兜底"同资源同一时间最多一个 pending 申请"的并发（对齐 workflow_instance.pendingKey 模式）
     * 生成列禁止写入——必须 @TableField(exist = false)，否则 MyBatis-Plus 会把它带进 INSERT/UPDATE 报错
     */
    @TableField(exist = false)
    private String pendingKey;

    /**
     * 处理管理员 ID
     */
    private Long handledBy;

    /**
     * 处理时间
     */
    private Date handledAt;

    /**
     * 处理备注（驳回原因回显用户端）
     */
    private String remark;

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
