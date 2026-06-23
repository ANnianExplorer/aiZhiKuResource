package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentLikeRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.CommentLike;
import com.yzh.aizhikuresourcebackend.mapper.CommentLikeMapper;
import com.yzh.aizhikuresourcebackend.service.CommentLikeService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

/**
* @author yzh
* @description 针对表【comment_like(评论点赞表（物理删除）)】的数据库操作Service实现
* @createDate 2026-06-23 15:45:42
*/
@Service
public class CommentLikeServiceImpl extends ServiceImpl<CommentLikeMapper, CommentLike> implements CommentLikeService{

    @Override
    public boolean toggleCommentLike(Long userId, CommentLikeRequest request, HttpServletRequest httpRequest) {
        return false;
    }
}




