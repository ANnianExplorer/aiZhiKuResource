package com.yzh.aizhikuresourcebackend.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 用户
 * @TableName user
 */
@TableName(value ="user")
@Data
public class User implements Serializable {
    /**
     * id
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 账号
     */
    private String userAccount;

    /**
     * 密码
     */
    private String userPassword;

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
     * 系统用户角色：user / admin / ban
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
     * 是否删除
     */
    @TableLogic
    private Integer isDelete;

    /**
     * 手机号
     */
    private String phone;

    /**
     * 邮箱
     */
    private String email;

    /**
     * 登录失败次数
     */
    private Integer loginFailCount;   // 连续登录失败次数

    /**
     * 锁定截止时间
     */
    private Date lockUntil;           // 账号锁定截止时间

    /**
     * Token版本号
     */
    private Integer tokenVersion;     // ← 【新增】Token版本号


    /**
     * 是否需要重置密码：0=不需要，1=需要（手机号/邮箱首次自动注册时设为1）
     */
    private Integer needResetPassword;


    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}