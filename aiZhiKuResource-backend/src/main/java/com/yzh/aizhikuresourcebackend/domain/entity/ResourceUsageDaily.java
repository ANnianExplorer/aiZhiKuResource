package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 上传额度日用量（resource_usage_daily）。
 *
 * <p>维度 + 主体 + 类型 + 日期唯一；所有扣减都在事务内以条件 UPDATE 完成，
 * 避免 Redis 重启重置硬日额度。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Data
@TableName("resource_usage_daily")
public class ResourceUsageDaily implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 北京时间自然日；预占时固定（跨午夜按预占当天结算）。 */
    @TableField("usageDate")
    private LocalDate usageDate;

    /** USER_COUNT / SITE_BYTES / SITE_COUNT。 */
    @TableField("dimension")
    private String dimension;

    /** 用户 ID 或 SITE。 */
    @TableField("subject")
    private String subject;

    /** picture / document / video / all。 */
    @TableField("resourceType")
    private String resourceType;

    @TableField("usedCount")
    private Long usedCount;

    @TableField("usedBytes")
    private Long usedBytes;

    @TableField("createTime")
    private LocalDateTime createTime;

    @TableField("updateTime")
    private LocalDateTime updateTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
