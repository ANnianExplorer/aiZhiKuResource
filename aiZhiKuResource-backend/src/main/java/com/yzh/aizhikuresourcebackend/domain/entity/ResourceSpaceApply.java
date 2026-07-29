package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 资源跨空间共享映射表
 * @TableName resource_space_apply
 */
@TableName(value ="resource_space_apply")
@Data
public class ResourceSpaceApply implements Serializable {
    /**
     * id (工作流审批)
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 源资源类型 picture/document/video
     */
    private String bizType;

    /**
     * 源资源 ID
     */
    private Long bizId;

    /**
     * 资源所属空间
     */
    private Long sourceSpaceId;

    /**
     * 目标共享空间
     */
    private Long targetSpaceId;

    /**
     * 发起人
     */
    private Long applicantId;

    /**
     * 共享状态: pending/approved/rejected
     */
    private String status;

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