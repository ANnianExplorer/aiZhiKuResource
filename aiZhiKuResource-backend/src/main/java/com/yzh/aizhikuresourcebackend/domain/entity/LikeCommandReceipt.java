package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 点赞命令幂等回执。
 *
 * <p>{@code (userId, requestId)} 唯一键是第一道幂等闸门：并发重复请求
 * 只有一个能插入，另一个回读同一条回执。{@code payloadHash} 用于识别
 * “同一个 requestId 被拿去做另一条命令”的客户端错误。
 *
 * @author yzh
 * @since 2026/11/17
 */
@TableName("like_command_receipt")
@Data
public class LikeCommandReceipt implements Serializable {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 操作用户 ID
     */
    private Long userId;

    /**
     * 客户端生成的规范 UUID
     */
    private String requestId;

    /**
     * 命令载荷的 SHA-256，用于检测 requestId 复用
     */
    private String payloadHash;

    /**
     * 资源类型：picture/document/video
     */
    private String targetType;

    /**
     * 资源 ID
     */
    private Long targetId;

    /**
     * 目标状态：0=取消，1=点赞
     */
    private Integer desiredState;

    /**
     * 客户端期望的关系版本
     */
    private Long expectedVersion;

    /**
     * 终态枚举名，见 LikeCommandStatusEnum
     */
    private String outcome;

    /**
     * 生效后的关系版本；未落库时为 null
     */
    private Long resultVersion;

    /**
     * 生效后的目标状态；未落库时为 null
     */
    private Integer resultLiked;

    /**
     * 是否真正改变关系：0=否，1=是
     */
    private Integer changed;

    /**
     * 是否需要批量应用计数：0=否，1=是
     *
     * <p>仅当 APPLIED + changed + 事务内未写检查点时置 1；批量应用成功后在同一
     * 事务清 0。该字段是计数事件 outbox，不参与用户状态版本。
     */
    private Integer countPending;

    /**
     * 创建时间（数据库维护）
     */
    private Date createTime;

    /**
     * 最后更新时间（数据库维护）
     */
    private Date updateTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
