package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentLikeRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.CommentLike;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.CommentLikeMapper;
import com.yzh.aizhikuresourcebackend.service.CommentLikeService;
import com.yzh.aizhikuresourcebackend.utils.IpUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
* @author yzh
* @description 针对表【comment_like(评论点赞表（物理删除）)】的数据库操作Service实现
* @createDate 2026-06-23 15:45:42
*/
@Service
@Slf4j
public class CommentLikeServiceImpl extends ServiceImpl<CommentLikeMapper, CommentLike> implements CommentLikeService{

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 评论点赞/取消（物理删除 + 通知）
     */
    @Override
    @Transactional
    public boolean toggleCommentLike(Long userId, CommentLikeRequest request,
                                     HttpServletRequest httpRequest) {
        Long commentId = request.getCommentId();
        CommentLike existing = this.baseMapper.selectOne(new LambdaQueryWrapper<CommentLike>()
                        .eq(CommentLike::getUserId, userId)
                        .eq(CommentLike::getCommentId, commentId)
        );

        if (existing != null) {
            // 取消点赞（物理删除）
            boolean b = this.removeById(existing.getId());
            ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "取消点赞失败");
            decrementCommentLikeCount(commentId);
            return false;
        } else {
            CommentLike like = new CommentLike();
            like.setUserId(userId);
            like.setCommentId(commentId);
            like.setSource("web");
            like.setIp(IpUtils.getClientIp(httpRequest));
            try {
                this.save(like);
            } catch (DuplicateKeyException e) {
                log.warn("并发评论点赞冲突，忽略: userId={}, commentId={}", userId, commentId);
                return true;
            }
            incrementCommentLikeCount(commentId);

            // 发送点赞通知
            // commentMessageService.sendLikeNotification(userId, commentId);
            return true;
        }
    }

    /**
     * 评论点赞计数用 Redis，定时回写 DB
     */
    private void incrementCommentLikeCount(Long commentId) {
        String key = "aiZhiKu:comment:like:count:" + commentId;
        stringRedisTemplate.opsForValue().increment(key);
    }

    private void decrementCommentLikeCount(Long commentId) {
        String key = "aiZhiKu:comment:like:count:" + commentId;
        stringRedisTemplate.opsForValue().decrement(key);
    }


}




