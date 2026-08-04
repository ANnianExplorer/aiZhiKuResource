package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 敏感词表
 *
 * @TableName sensitive_word
 */
@TableName(value = "sensitive_word")
@Data
public class SensitiveWord implements Serializable {
    /**
     * 主键
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 敏感词
     */
    private String word;

    /**
     * 1=直接拒绝 2=替换放行
     */
    private Integer strategy;

    /**
     * 1=启用 0=停用
     */
    private Integer status;

    /**
     * 0=active 1=deleted（逻辑删除）
     */
    @TableLogic
    private Integer isDelete;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}