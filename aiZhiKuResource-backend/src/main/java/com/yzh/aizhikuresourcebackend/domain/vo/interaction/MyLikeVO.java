package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 我的点赞历史 VO（用户查看自己点过赞的资源）
 * 对应接口：GET /resource/my/likes
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class MyLikeVO implements Serializable {

    /**
     * 点赞 id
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
     * 点赞时间
     */
    private Date createTime;

    /** ── 关联资源信息（根据 targetType 动态填充）── */
    /**
     * 资源标题（图片名 / 文档名）
     */
    private String targetTitle;

    /**
     * 资源缩略图 URL
     */
    private String targetThumbnail;

    /**
     * 资源作者名称
     */
    private String targetAuthorName;

    private static final long serialVersionUID = 1L;
}