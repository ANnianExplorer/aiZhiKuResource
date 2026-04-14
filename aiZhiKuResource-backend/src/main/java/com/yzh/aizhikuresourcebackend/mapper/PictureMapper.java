package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author yzh
* @description 针对表【picture(图片)】的数据库操作Mapper
* @createDate 2026-04-14 14:50:39
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.Picture
*/
@Mapper
public interface PictureMapper extends BaseMapper<Picture> {

}




