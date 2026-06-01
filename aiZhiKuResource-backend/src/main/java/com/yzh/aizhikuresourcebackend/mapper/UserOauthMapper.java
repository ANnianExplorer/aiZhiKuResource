package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;
import org.apache.ibatis.annotations.Mapper;

/**
* @author yzh
* @description 针对表【user_oauth(第三方登录关联表（支持一个用户绑定多个平台）)】的数据库操作Mapper
* @createDate 2026-06-01 19:01:33
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.UserOauth
*/
@Mapper
public interface UserOauthMapper extends BaseMapper<UserOauth> {

}




