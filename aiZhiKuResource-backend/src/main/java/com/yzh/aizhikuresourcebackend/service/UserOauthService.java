package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;

/**
* @author yzh
* @description 针对表【user_oauth(第三方登录关联表（支持一个用户绑定多个平台）)】的数据库操作Service
* @createDate 2026-06-01 19:01:33
*/
public interface UserOauthService extends IService<UserOauth> {

}
