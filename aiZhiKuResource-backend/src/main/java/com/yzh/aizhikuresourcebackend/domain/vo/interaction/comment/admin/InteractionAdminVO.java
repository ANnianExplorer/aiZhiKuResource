package com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 互动记录详情 VO — 管理端
 * 用于：管理端查看单条点赞/收藏记录详情（含用户来源信息）
 * 对应接口：GET /admin/resource/interaction/detail
 *
 * 管理端额外字段：
 *   - 用户 IP、来源（web/ios/android）、UserAgent
 *   - 可用于排查异常互动行为
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class InteractionAdminVO implements Serializable {

    /**
     * 互动记录 ID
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
     * 互动类型：like/favorite
     */
    private String interactionType;

    /** ── 操作用户 ── */
    private Long userId;
    private String userName;
    private String userAvatar;

    /** ── 收藏夹信息（仅 favorite 类型）── */
    private Long folderId;
    private String folderName;

    /** ── 来源信息（管理端专用）── */
    private String source;
    private String ip;
    private String userAgent;

    /** ── 时间 ── */
    private Date createTime;

    private static final long serialVersionUID = 1L;
}