package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.CommentLike;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author yzh
* @description 针对表【comment_like(评论点赞表（物理删除）)】的数据库操作Mapper
* @createDate 2026-06-23 15:45:42
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.CommentLike
*/
@Mapper
public interface CommentLikeMapper extends BaseMapper<CommentLike> {

}




