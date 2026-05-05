package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.SpaceUser;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author yzh
* @description 针对表【space_user(空间用户关联)】的数据库操作Mapper
* @createDate 2026-05-05 17:42:38
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.SpaceUser
*/
@Mapper
public interface SpaceUserMapper extends BaseMapper<SpaceUser> {

}




