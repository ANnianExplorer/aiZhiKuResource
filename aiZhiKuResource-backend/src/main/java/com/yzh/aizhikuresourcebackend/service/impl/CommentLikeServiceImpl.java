package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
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

import java.util.*;
import java.util.stream.Collectors;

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
     * 批量查当前用户对一批评论的点赞状态
     *
     * @param userId     用户ID
     * @param commentIds 评论ID
     * @return 评论点赞状态
     */
    @Override
    public Set<Long> batchGetCommentLikeSatus(Long userId, Set<Long> commentIds) {
        if (userId == null || CollUtil.isEmpty(commentIds)) return Collections.emptySet();
        LambdaQueryWrapper<CommentLike> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(CommentLike::getUserId, userId)
                .in(CommentLike::getCommentId, commentIds);
        List<CommentLike> commentLikes = this.list(queryWrapper);
        return commentLikes.stream()
                .map(CommentLike::getCommentId)
                .collect(Collectors.toSet());
    }

    /**
     * 批量获取 Redis 中评论点赞的增量（相对于 DB 的差值）
     */
    @Override
    public Map<Long, Integer> batchGetRedisLikeDeltas(Set<Long> commentIds) {
        if (CollUtil.isEmpty(commentIds)) return Collections.emptyMap();
        List<String> keys = commentIds.stream()
                .map(id -> "aiZhiKu:comment:like:count:" + id)
                .toList();
        List<String> values = stringRedisTemplate.opsForValue().multiGet(keys);
        Map<Long, Integer> result = new HashMap<>();
        Long[] idArray = commentIds.toArray(new Long[0]);
        if (values != null) {
            for (int i = 0; i < idArray.length; i++) {
                String val = (i < values.size()) ? values.get(i) : null;
                if (val != null) {
                    try {
                        result.put(idArray[i], Integer.parseInt(val));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return result;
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




