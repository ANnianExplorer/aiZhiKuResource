package com.yzh.aizhikuresourcebackend.config.auth;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 用户上下文信息
 *
 * @author yzh
 * @since 2026/6/1
 **/
@Data
@AllArgsConstructor
public class UserContextDTO {

    private Long userId;

    private String userRole;
}