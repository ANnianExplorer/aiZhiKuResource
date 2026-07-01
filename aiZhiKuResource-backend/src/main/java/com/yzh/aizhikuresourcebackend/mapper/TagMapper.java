package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.Tag;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author yzh
 * @description 针对表【tag(标签表)】的数据库操作Mapper
 * @createDate 2026-06-30 17:36:07
 * @Entity com.yzh.aizhikuresourcebackend.domain.entity.Tag
 */
@Mapper
public interface TagMapper extends BaseMapper<Tag> {

}




