package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.service.VideoService;
import com.yzh.aizhikuresourcebackend.mapper.VideoMapper;
import org.springframework.stereotype.Service;

/**
* @author yzh
* @description 针对表【video(视频资源表)】的数据库操作Service实现
* @createDate 2026-07-07 17:46:17
*/
@Service
public class VideoServiceImpl extends ServiceImpl<VideoMapper, Video>
    implements VideoService{

}




