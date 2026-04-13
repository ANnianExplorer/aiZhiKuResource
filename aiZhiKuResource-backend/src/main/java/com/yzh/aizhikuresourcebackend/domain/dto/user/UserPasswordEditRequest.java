package com.yzh.aizhikuresourcebackend.domain.dto.user;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
public class UserPasswordEditRequest implements Serializable {

    /**
     * id
     */
    private Long id;

    /**
     * 旧密码
     */

    private String oldPassword;

    /**
     * 用户密码
     */
    private String newPassword;

    /**
     * 确认密码
     */
    private String checkPassword;



    private static final long serialVersionUID = 1L;
}