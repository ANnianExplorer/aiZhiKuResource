package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
* @author yzh
* @description 针对表【user_oauth(第三方登录关联表（支持一个用户绑定多个平台）)】的数据库操作Mapper
* @createDate 2026-06-01 19:01:33
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.UserOauth
*/
@Mapper
public interface UserOauthMapper extends BaseMapper<UserOauth> {

    /**
     * 根据平台类型 + openId 查找关联记录
     * 用于微信扫码登录时判断用户是否已注册
     */
    @Select("SELECT * FROM user_oauth WHERE oauthType = #{oauthType} AND openId = #{openId} LIMIT 1")
    UserOauth findByTypeAndOpenId(@Param("oauthType") String oauthType,
                                  @Param("openId") String openId);
}




