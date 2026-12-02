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
 * 上传请求记录（resource_admission_request）。
 *
 * <p>用户 + 操作 ID 唯一：同一 ID 重试只能绑定原目标与文件指纹。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Data
@TableName("resource_admission_request")
public class ResourceAdmissionRequest implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long attempt;
    @TableField("sharedSubmission")
    private Boolean sharedSubmission;

    @TableField("userId")
    private Long userId;

    @TableField("requestId")
    private String requestId;

    @TableField("resourceType")
    private String resourceType;

    @TableField("operation")
    private String operation;

    @TableField("targetId")
    private Long targetId;

    @TableField("spaceId")
    private Long spaceId;

    /** 文件内容 / URL 文本的 SHA-256。 */
    @TableField("fingerprint")
    private String fingerprint;

    /** RESERVED / SETTLED / CLEANUP_PENDING / RELEASED。 */
    @TableField("status")
    private String status;

    @TableField("reservedBytes")
    private Long reservedBytes;

    @TableField("actualBytes")
    private Long actualBytes;

    @TableField("resourceId")
    private Long resourceId;

    @TableField("objectKey")
    private String objectKey;

    @TableField("usageDate")
    private LocalDate usageDate;

    @TableField("userCountReserved")
    private Boolean userCountReserved;

    @TableField("siteBytesReserved")
    private Boolean siteBytesReserved;

    @TableField("siteCountReserved")
    private Boolean siteCountReserved;

    @TableField("failReason")
    private String failReason;

    @TableField("createTime")
    private LocalDateTime createTime;

    @TableField("updateTime")
    private LocalDateTime updateTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
