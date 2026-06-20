package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 第三方登录关联表（支持一个用户绑定多个平台）
 * @TableName user_oauth
 */
@TableName(value ="user_oauth")
@Data
public class UserOauth implements Serializable {
    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 登录类型: wechat_mp / github 等
     */
    private String oauthType;

    /**
     * 第三方开放ID
     */
    private String openId;

    /**
     * 跨应用联合ID
     */
    private String unionId;

    /**
     * 第三方访问令牌
     */
    private String accessToken;

    /**
     * 令牌过期时间
     */
    private Date expireTime;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 是否删除
     */
//    @TableLogic
//    private Integer isDelete;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}