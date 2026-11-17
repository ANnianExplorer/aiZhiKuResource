package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 点赞关系版本与取消墓碑。
 *
 * <p>关系事实源仍是 {@code resource_interaction}（物理删除）；本表只记录
 * 每对 (资源, 用户) 的当前状态和单调递增版本，用于解决“取消后旧请求迟到”
 * 和“同 requestId 重放”两类问题。
 *
 * @author yzh
 * @since 2026/11/17
 */
@TableName("like_relation_state")
@Data
public class LikeRelationState implements Serializable {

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
     * 操作用户 ID
     */
    private Long userId;

    /**
     * 当前状态：0=未点赞，1=已点赞
     */
    private Integer liked;

    /**
     * 关系版本；每次命令（即使同态）都 +1，用于识别迟到命令
     */
    private Long version;

    /**
     * 最后更新时间（数据库维护）
     */
    private Date updateTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
