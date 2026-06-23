package com.yzh.aizhikuresourcebackend.domain.vo.interaction.folder;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 收藏夹 VO — 用户端
 * 对应接口：GET /favorite/folder/list
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class FavoriteFolderVO implements Serializable {

    /**
     *  id
     */
    private Long id;

    /**
     *  收藏夹名称
     */
    private String name;

    /**
     *  描述
     */
    private String description;

    /**
     *  封面图片
     */
    private String coverImage;

    /**
     *  是否默认收藏夹
     */
    private Integer isDefault;

    /**
     *  资源数量
     */
    private Integer resourceCount;

    /**
     *  排序序号
     */
    private Integer sortOrder;

    /**
     *  是否私有
     */
    private Integer isPrivate;

    /**
     *  创建时间
     */
    private Date createTime;

    private static final long serialVersionUID = 1L;
}