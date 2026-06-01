package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;
import com.yzh.aizhikuresourcebackend.mapper.UserOauthMapper;
import com.yzh.aizhikuresourcebackend.service.UserOauthService;
import org.springframework.stereotype.Service;

/**
* @author yzh
* @description 针对表【user_oauth(第三方登录关联表（支持一个用户绑定多个平台）)】的数据库操作Service实现
* @createDate 2026-06-01 19:01:33
*/
@Service
public class UserOauthServiceImpl extends ServiceImpl<UserOauthMapper, UserOauth> implements UserOauthService{

}




