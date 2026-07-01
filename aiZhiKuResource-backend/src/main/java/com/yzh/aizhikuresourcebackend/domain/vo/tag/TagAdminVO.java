package com.yzh.aizhikuresourcebackend.domain.vo.tag;

import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 标签视图对象 (管理后台专用)
 *
 * @author yzh
 * @since 2026-06-30
 */
@Data
public class TagAdminVO implements Serializable {

    /**
     * 标签ID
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
     * 描述
     */
    private String description;

    /**
     * 资源数量
     */
    private Integer resourceCount;

    /**
     * 来源：system / user
     */
    private String source;

    /**
     * 状态：0=禁用 1=启用
     */
    private Integer status;

    /**
     * 是否官方标签
     */
    private Integer isOfficial;

    // =================
    // 关联用户
    private Long creatorId;

    private UserVO creator;

    // =================
    // 关联资源
    private List<ResourceTagVO> resourceTag;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 编辑时间
     */
    private Date editTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    private static final long serialVersionUID = 1L;
}