package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.FavoriteFolder;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author yzh
* @description 针对表【favorite_folder(收藏夹表)】的数据库操作Mapper
* @createDate 2026-06-23 15:45:42
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.FavoriteFolder
*/
@Mapper
public interface FavoriteFolderMapper extends BaseMapper<FavoriteFolder> {

}




