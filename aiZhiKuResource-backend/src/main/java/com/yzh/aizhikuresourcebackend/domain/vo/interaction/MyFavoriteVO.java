package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 我的收藏列表 VO（用户查看自己收藏的资源）
 * 对应接口：GET /resource/my/favorites
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class MyFavoriteVO implements Serializable {

    /**
     * 收藏ID
     */
    private Long id;

    /**
     * 资源类型
     */
    private String targetType;

    /**
     * 资源ID
     */
    private Long targetId;

    /**
     * 所属收藏夹ID
     */
    private Long folderId;

    /**
     * 所属收藏夹名称
     */
    private String folderName;

    /**
     * 收藏时间
     */
    private Date createTime;

    /** ── 关联资源信息 ── */
    /**
     * 资源标题（图片名 / 文档名）
     */
    private String targetTitle;

    /**
     * 缩略图
     */
    private String targetThumbnail;

    /**
     * 作者名称
     */
    private String targetAuthorName;

    private static final long serialVersionUID = 1L;
}