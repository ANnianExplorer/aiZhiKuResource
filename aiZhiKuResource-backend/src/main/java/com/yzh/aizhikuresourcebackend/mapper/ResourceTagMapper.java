package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceTag;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author yzh
 * @description 针对表【resource_tag(资源-标签关联表)】的数据库操作Mapper
 * @createDate 2026-06-30 17:36:07
 * @Entity com.yzh.aizhikuresourcebackend.domain.entity.ResourceTag
 */
@Mapper
public interface ResourceTagMapper extends BaseMapper<ResourceTag> {

}




