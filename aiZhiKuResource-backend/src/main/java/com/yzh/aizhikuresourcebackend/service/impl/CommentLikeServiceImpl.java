package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentLikeRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Comment;
import com.yzh.aizhikuresourcebackend.domain.entity.CommentLike;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.CommentLikeMapper;
import com.yzh.aizhikuresourcebackend.service.CommentLikeService;
import com.yzh.aizhikuresourcebackend.service.CommentService;
import com.yzh.aizhikuresourcebackend.utils.IpUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;



/**
 * @author yzh
 * @description 针对表【comment_like(评论点赞表（物理删除）)】的数据库操作Service实现
 * @createDate 2026-06-23 15:45:42
 */
@Service
@Slf4j
public class CommentLikeServiceImpl extends ServiceImpl<CommentLikeMapper, CommentLike> implements CommentLikeService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private CommentService commentService;

    /**
     * 点赞同步配置
     * SYNC_INTERVAL_HOURS: 定时任务执行间隔（小时）
     * TTL_MULTIPLIER: Redis key 过期时间 = 间隔 × 倍数，保证至少有一次 sync 窗口
     */
    private static final long SYNC_INTERVAL_HOURS = 24;
    private static final int TTL_MULTIPLIER = 3;
    private static final Duration KEY_TTL = Duration.ofHours(SYNC_INTERVAL_HOURS * TTL_MULTIPLIER);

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
     * 增加定时任务，没 24 小时将redis中的评论点赞数写入数据库，避免数据丢失，同时设置 缓存过期时间
     */
//    @Scheduled(fixedRate = 86400000)
//    @Transactional
//    @Override
//    public void syncCommentLikeCountToDB2() {
//        LambdaQueryWrapper<Comment> queryWrapper = new LambdaQueryWrapper<>();
//        queryWrapper.select(Comment::getId, Comment::getLikeCount);
//        List<Comment> comments = commentService.list(queryWrapper);
//        final int[] dbCount = new int[1];
//        Map<Long, Integer> redisCountMap = new HashMap<>();
//        comments.forEach(comment -> {
//            Long commentId = comment.getId();
//            String key = "aiZhiKu:comment:like:count:" + commentId;
//            String redisCountStr = stringRedisTemplate.opsForValue().get(key);
//            if (redisCountStr != null) {
//                try {
//                    dbCount[0] = Integer.parseInt(redisCountStr);
//                    if (dbCount[0] != comment.getLikeCount()) {
//                        redisCountMap.put(commentId, dbCount[0]);
//                    }
//                } catch (NumberFormatException e) {
//                    log.error("Invalid like count in Redis for commentId {}: {}", commentId, redisCountStr);
//                }
//            } else {
//                redisCountMap.put(commentId, comment.getLikeCount());
//                stringRedisTemplate.opsForValue().set(key, String.valueOf(dbCount[0]), Duration.ofDays(1));
//            }
//        });
//
//        // 批量更新数据库
//        if (!redisCountMap.isEmpty()) {
//            commentService.updateBatchById(
//                    redisCountMap.entrySet()
//                            .stream()
//                            .map(entry -> {
//                                Comment comment = new Comment();
//                                comment.setId(entry.getKey());
//                                comment.setLikeCount(entry.getValue());
//                                return comment;
//                            })
//                            .toList());
//        }
//    }
    @Scheduled(fixedRate = 86400000) // 每 24 小时执行一次
    @Transactional
    @Override
    public void syncCommentLikeCountToDB() {
        // 1. 扫描所有 comment like delta keys
        Set<String> keys = stringRedisTemplate.keys("aiZhiKu:comment:like:count:*");
        if (keys == null || keys.isEmpty()) return;

        // 2. 批量读取 delta 值
        List<String> values = stringRedisTemplate.opsForValue().multiGet(keys);
        if (values == null) return;

        List<String> keyList = new ArrayList<>(keys); // 创建一个列表，用于存储 key
        Map<Long, Integer> deltaMap = new HashMap<>();// 创建一个 Map，用于存储 delta，key 为 commentId，value 为 delta（增量）

        for (int i = 0; i < keyList.size(); i++) {
            String val = values.get(i);
            if (val == null) continue;
            try {
                int delta = Integer.parseInt(val);
                if (delta == 0) continue;
                // 从 key 中提取 commentId
                Long commentId = Long.parseLong(keyList.get(i).replace("aiZhiKu:comment:like:count:", ""));
                deltaMap.put(commentId, delta);
            } catch (NumberFormatException e) {
                log.error("解析 Redis key 失败: {}", keyList.get(i));
            }
        }
        if (deltaMap.isEmpty()) return;

        // 3. 批量更新 DB：likeCount = likeCount + delta
        UpdateWrapper<Comment> wrapper = new UpdateWrapper<>();
        StringBuilder caseSql = new StringBuilder("CASE id ");
        List<Long> ids = new ArrayList<>();

        deltaMap.forEach((commentId, delta) -> {
            caseSql.append("WHEN ")
                    .append(commentId)
                    .append(" THEN likeCount + ")
                    .append(delta)
                    .append(" ");
            ids.add(commentId);
        });
        caseSql.append("END");

        wrapper.setSql("likeCount = " + caseSql).in("id", ids);
        boolean update = commentService.update(wrapper);
        ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "定时更新点赞数失败");

//        // 构造 CASE WHEN 语句
//        StringBuilder sql = new StringBuilder("CASE id ");
//        List<Long> ids = new ArrayList<>();
//        deltaMap.forEach((commentId, delta) -> {
//            sql.append("WHEN ").append(commentId).append(" THEN likeCount + ")
//                    .append(delta).append(" ");
//            ids.add(commentId);
//        });
//        sql.append("END");
//
//        // UPDATE comment SET likeCount = CASE id WHEN 1 THEN likeCount+1 WHEN 2 THEN likeCount-1 END WHERE id IN (1,2)
//        commentService.update()
//                .setSql("likeCount = " + sql)
//                .in("id", ids)
//                .update();

        // 4. 删除已同步的 keys
        stringRedisTemplate.delete(keys);
    }
    /**
     * UPDATE comment SET likeCount = CASE id
     *     WHEN 101 THEN likeCount + 3
     *     WHEN 102 THEN likeCount - 1
     *     WHEN 103 THEN likeCount + 5
     *   END
     *   WHERE id IN (101, 102, 103)
     */

    /**
     * 评论点赞计数用 Redis，定时回写 DB
     * 首次写入时设置 48 小时过期，防止 key 无限增长
     */
    private void incrementCommentLikeCount(Long commentId) {
        String key = "aiZhiKu:comment:like:count:" + commentId;
        stringRedisTemplate.opsForValue().increment(key);
        setExpireIfNeeded(key);
    }

    private void decrementCommentLikeCount(Long commentId) {
        String key = "aiZhiKu:comment:like:count:" + commentId;
        stringRedisTemplate.opsForValue().decrement(key);
        setExpireIfNeeded(key);
    }

    /**
     * 设置 key 的过期时间，如果 key 已经有过期时间，则不设置
     */
    private void setExpireIfNeeded(String key) {
        Long ttl = stringRedisTemplate.getExpire(key);
        if (ttl != null && ttl < 0) {
            stringRedisTemplate.expire(key, KEY_TTL);
        }
    }

}




