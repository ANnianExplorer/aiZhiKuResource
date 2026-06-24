package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 点赞用户列表 VO（查看谁赞了某资源）
 * 对应接口：GET /resource/likes
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class LikerVO implements Serializable {

    /**
     * 点赞 ID （互动id）
     */
    private Long id;

    /**
     * 点赞用户 ID
     */
    private Long userId;

    /**
     * 用户昵称
     */
    private String userName;

    /**
     * 用户头像
     */
    private String userAvatar;

    /**
     * 点赞时间
     */
    private Date createTime;

    private static final long serialVersionUID = 1L;
}