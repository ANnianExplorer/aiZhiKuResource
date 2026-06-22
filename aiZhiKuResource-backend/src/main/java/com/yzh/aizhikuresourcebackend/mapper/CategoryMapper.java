package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.Category;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author yzh
 * @description 针对表【category(资源分类表)】的数据库操作Mapper
 * @createDate 2026-06-21 18:51:40
 * @Entity com.yzh.aizhikuresourcebackend.domain.entity.Category
 */
@Mapper
public interface CategoryMapper extends BaseMapper<Category> {

}




