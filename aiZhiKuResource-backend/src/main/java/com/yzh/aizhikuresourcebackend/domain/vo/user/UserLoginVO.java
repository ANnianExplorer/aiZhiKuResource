package com.yzh.aizhikuresourcebackend.domain.vo.user;

import lombok.Data;

import java.util.Date;

/**
 * 用户登录返回类
 *
 * @author yzh
 * @since 2026/4/12
 **/
@Data
public class UserLoginVO {
    /**
     * id
     */
    private Long id;

    /**
     * 账号
     */
    private String userAccount;

    /**
     * 用户昵称
     */
    private String userName;

    /**
     * 用户头像
     */
    private String userAvatar;

    /**
     * 用户简介
     */
    private String userProfile;

    /**
     * 用户角色：user/admin
     */
    private String userRole;

    /**
     * 编辑时间
     */
    private Date editTime;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 是否需要重置密码：0=不需要，1=需要（手机号/邮箱首次自动注册时设为1）
     */
    private Integer needResetPassword;

    private static final long serialVersionUID = 1L;
}
