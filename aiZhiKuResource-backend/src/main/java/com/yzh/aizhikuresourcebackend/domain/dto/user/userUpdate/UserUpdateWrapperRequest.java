package com.yzh.aizhikuresourcebackend.domain.dto.user.userUpdate;

import lombok.Data;

/**
 * @author yzh
 * @since 2026/4/12
 *
 * 用户更新请求封装，包含用户基本信息更新和密码更新
 * 避免两个@RequestBody导致的参数绑定问题
 */

@Data
public class UserUpdateWrapperRequest {
    /**
     * 用户基本信息更新
     */
    private UserOnlyUpdateRequest updateRequest;

    /**
     * 用户密码更新
     */
    private UserPasswordEditRequest editRequest;
}