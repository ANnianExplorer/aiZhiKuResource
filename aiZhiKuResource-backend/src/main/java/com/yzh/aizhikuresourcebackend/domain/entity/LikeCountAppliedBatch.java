package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 计数排水幂等批次。
 *
 * <p>每次排水生成一个 {@code batchId}，DB 事务先 {@code INSERT IGNORE}
 * 本表再累加检查点。若进程在“DB 已提交、WAL 未删”之间崩溃，下一轮重放
 * 会因唯一键冲突直接跳过，避免同一批 delta 被应用两次。
 *
 * @author yzh
 * @since 2026/11/17
 */
@TableName("like_count_applied_batch")
@Data
public class LikeCountAppliedBatch implements Serializable {

    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 批次号（UUID） */
    private String batchId;

    /** 本批资源数 */
    private Integer itemCount;

    /** 创建时间（数据库维护） */
    private Date createTime;

    private static final long serialVersionUID = 1L;
}
