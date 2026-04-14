package com.yzh.aizhikuresourcebackend.domain.dto.user.userUpdate;

import lombok.Data;

import java.io.Serializable;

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