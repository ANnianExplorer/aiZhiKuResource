package com.yzh.aizhikuresourcebackend.domain.dto.tag;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 查询资源标签请求 -- 管理员
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TagQueryRequest extends PageRequest implements Serializable {
    /**
     * id
     */
    private Long id;

    /**
     * 标签名称
     */
    private String name;

    /**
     * 标签图标URL
     */
    private String icon;

    /**
     * 标签颜色（HEX）
     */
    private String color;

    /**
     * 标签描述
     */
    private String description;

    /**
     * 关联资源数（冗余计数）
     */
    private Integer resourceCount;

    /**
     * 来源：system=系统预设 user=用户创建
     */
    private String source;

    /**
     * 创建者ID（用户创建时）
     */
    private Long creatorId;

    /**
     * 状态：0=禁用 1=启用
     */
    private Integer status;

    /**
     * 是否官方标签：0=否 1=是（官方标签优先展示）
     */
    private Integer isOfficial;

    /**
     * 模糊查询字段
     */
    private String searchText;

    /**
     * 创建时间
     */
    private Date startTime;

    /**
     * 修改时间
     */
    private Date endTime;

    private static final long serialVersionUID = 1L;
}