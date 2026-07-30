package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 微信模板消息推送记录
 * @TableName wechat_push_log
 */
@TableName(value ="wechat_push_log")
@Data
public class WechatPushLog implements Serializable {
    /**
     * 主键
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 业务类型：workflow_approved / workflow_rejected / workflow_cancelled / workflow_pending_approval
     */
    private String bizType;

    /**
     * 关联业务ID（工作流实例ID的字符串形式）
     */
    private String bizId;

    /**
     * 推送目标用户ID
     */
    private Long receiverUserId;

    /**
     * 推送目标openId（失败时可能为NULL，待查）
     */
    private String openId;

    /**
     * 使用的模板ID（审计用，记录推送时使用的模板）
     */
    private String templateId;

    /**
     * 推送内容快照（模板字段的完整 JSON，用于排查和历史回溯）
     */
    private Object pushContent;

    /**
     * 0=待推送 1=成功 2=失败(可重试) 3=用户未关注(不可重试)
     */
    private Integer status;

    /**
     * 微信返回的 errcode（成功时为空）
     */
    private String errorCode;

    /**
     * 失败原因（微信 errmsg 或 Java 异常信息）
     */
    private String errorMsg;

    /**
     * 已重试次数
     */
    private Integer retryCount;

    /**
     * 最大重试次数
     */
    private Integer maxRetryCount;

    /**
     * 实际推送成功时间
     */
    private Date pushTime;

    /**
     * 下次重试时间（指数退避：5min → 15min → 30min）
     */
    private Date nextRetryTime;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    private static final long serialVersionUID = 1L;
}