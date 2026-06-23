package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentLikeRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.CommentLike;
import jakarta.servlet.http.HttpServletRequest;

/**
* @author yzh
* @description 针对表【comment_like(评论点赞表（物理删除）)】的数据库操作Service
* @createDate 2026-06-23 15:45:42
*/
public interface CommentLikeService extends IService<CommentLike> {
    /**
     * 评论点赞/取消
     *
     * @param userId 用户ID
     * @param request 点赞请求对象，包含评论ID
     * @return 点赞成功返回true，取消点赞成功返回false
     */
    boolean toggleCommentLike(Long userId, CommentLikeRequest request, HttpServletRequest httpRequest);

}
