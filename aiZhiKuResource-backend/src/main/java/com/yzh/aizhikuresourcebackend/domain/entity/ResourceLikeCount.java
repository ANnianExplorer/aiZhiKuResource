package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 点赞计数检查点。
 *
 * <p>Stage 1 与关系/状态/回执在同一事务内维护；Stage 3 起 Redis 增量
 * 定期回刷到这里。该表可从 {@code resource_interaction} 全量重建，
 * 不是事实源，只是可对账的缓存检查点。
 *
 * @author yzh
 * @since 2026/11/17
 */
@TableName("resource_like_count")
@Data
public class ResourceLikeCount implements Serializable {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 资源类型：picture/document/video
     */
    private String targetType;

    /**
     * 资源 ID
     */
    private Long targetId;

    /**
     * 当前点赞总数
     */
    private Long likeCount;

    /**
     * 最后更新时间（数据库维护）
     */
    private Date updateTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
