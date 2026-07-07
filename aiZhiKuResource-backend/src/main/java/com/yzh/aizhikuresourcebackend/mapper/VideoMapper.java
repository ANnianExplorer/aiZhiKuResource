package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author yzh
* @description 针对表【video(视频资源表)】的数据库操作Mapper
* @createDate 2026-07-07 17:46:17
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.Video
*/
@Mapper
public interface VideoMapper extends BaseMapper<Video> {

}




