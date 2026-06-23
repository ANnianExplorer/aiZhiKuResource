package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInteraction;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author yzh
* @description 针对表【resource_interaction(资源互动表（点赞+收藏，物理删除）)】的数据库操作Mapper
* @createDate 2026-06-23 15:45:42
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.ResourceInteraction
*/
@Mapper
public interface ResourceInteractionMapper extends BaseMapper<ResourceInteraction> {

}




