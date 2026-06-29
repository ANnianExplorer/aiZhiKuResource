package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentLikeRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.CommentLike;
import jakarta.servlet.http.HttpServletRequest;

import java.util.Map;
import java.util.Set;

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

    /**
     * 批量获取评论点赞状态
     *
     * @param userId 用户ID
     * @param commentIds 评论ID列表
     * @return 评论点赞状态列表，true表示已点赞，false表示未点赞
     */
    Set<Long> batchGetCommentLikeSatus(Long userId, Set<Long> commentIds);

    /**
     * 批量获取评论点赞数增值
     *
     * @param commentIds 评论ID列表
     * @return 评论点赞数差值列表，key为评论ID，value为点赞数差值
     */
    Map<Long, Integer> batchGetRedisLikeDeltas(Set<Long> commentIds);

    /**
     * 同步评论点赞数到数据库
     */
    void syncCommentLikeCountToDB();
}
