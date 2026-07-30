package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentLikeRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Comment;
import com.yzh.aizhikuresourcebackend.domain.entity.CommentLike;
import com.yzh.aizhikuresourcebackend.domain.entity.Tag;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.mapper.CommentLikeMapper;
import com.yzh.aizhikuresourcebackend.service.CommentLikeService;
import com.yzh.aizhikuresourcebackend.service.CommentService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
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
    private CommonCacheManager commonCacheManager;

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
     * @param userId 用户ID
     * @param request 评论点赞请求
     * @param ip 用户IP
     * @param userAgent 用户浏览器信息
     * @return 点赞结果
     */
    @Override
    @Transactional
    public boolean toggleCommentLike(Long userId, CommentLikeRequest request, String ip, String userAgent) {
        Long commentId = request.getCommentId();

        Comment comment = commentService.getById(commentId);
        ThrowUtils.throwIf(
                comment == null || comment.getIsDelete() == 1, ErrorCode.NOT_FOUND_ERROR, "评论不存在"
        );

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
            like.setIp(ip);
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
//        List<String> keys = commentIds.stream()
//                .map(id -> "aiZhiKu:comment:like:count:" + id)
//                .toList();
//        List<String> values = stringRedisTemplate.opsForValue().multiGet(keys);
//        Long[] idArray = commentIds.toArray(new Long[0]);

        Map<Long, Integer> result = new HashMap<>();

        // // ❌ 错误：两次遍历 Set，顺序不保证一致
        // 改成使用 List 来保证顺序
        // ✅ 正确：统一用同一个有序 List
        List<Long> idList = new ArrayList<>(commentIds);
        List<String> keys = idList.stream().map(Object::toString).toList();
        Map<String, Integer> rawMap = commonCacheManager.batchGetCounters(
                CommonCacheManager.CACHE_COMMENT_LIKE_DELTA, keys
        );
        // 将 String key 转回 Long key
        rawMap.forEach((k, v) -> result.put(Long.parseLong(k), v));
        return result;
    }

    /**
     * 增加定时任务，没 24 小时将redis中的评论点赞数写入数据库，避免数据丢失，同时设置 缓存过期时间
     */
    // ── syncCommentLikeCountToDB ──────────────────────────────
    // 原来：手动 KEYS → MGET → DEL，三步直接操作 stringRedisTemplate
    // 现在：一次 drainCounters() 调用完成扫描+读值+删除，逻辑收束到门面
    @Scheduled(fixedRate = 86400000) // 每 24 小时执行一次
    @DistributedScheduledLock(key = "comment:syncCommentLikeCount", leaseSeconds = 600)
    @Transactional
    @Override
    public void syncCommentLikeCountToDB() {
        /// 1. 排水：扫描空间内所有 delta key，读值后立即删除
        //    返回 Map<commentId字符串, delta值>
//        Map<String, Integer> deltaMap = commonCacheManager.drainCounters(
//                CommonCacheManager.CACHE_COMMENT_LIKE_DELTA);
        Map<String, Integer> deltaMap = commonCacheManager.drainCountersWithWal(
                CommonCacheManager.CACHE_COMMENT_LIKE_DELTA);
        if (deltaMap.isEmpty()) return;

        // 2. 过滤 delta = 0 的条目（无实际变化，不写 DB）
        Map<Long, Integer> validDeltaMap = new HashMap<>();
        deltaMap.forEach((k, v) -> {
            if (v != 0) validDeltaMap.put(Long.parseLong(k), v);
        });
        if (validDeltaMap.isEmpty()) return;

        // 3. 批量更新 DB：likeCount = likeCount + delta（CASE WHEN 语句不变）
        try {
            // Step 2：批量写 DB（保留原有事务边界）
            doSyncToDb(validDeltaMap);
            // Step 3：写 DB 成功后才确认删除 WAL 快照——这一步之前如果进程崩溃，
            // 下次调度会重新发现快照并重放，deltas 不会丢失（最多重复应用，见下方幂等说明）
            commonCacheManager.ackDrainedCounters(CommonCacheManager.CACHE_COMMENT_LIKE_DELTA);
        } catch (Exception e) {
            log.error("syncTagResourceCount: 写 DB 失败，WAL 快照保留待下次重放", e);
            throw e;
        }
    }
    /**
     * 同步标签关联资源数（Redis delta → DB）
     */
    @Transactional(rollbackFor = Exception.class)
    protected void doSyncToDb(Map<Long, Integer> validDeltaMap) {
        // 3. 批量更新 DB：likeCount = likeCount + delta（CASE WHEN 语句不变）
        UpdateWrapper<Comment> wrapper = new UpdateWrapper<>();
        StringBuilder caseSql = new StringBuilder("CASE id ");
        List<Long> ids = new ArrayList<>();

        validDeltaMap.forEach((commentId, delta) -> {
            caseSql.append("WHEN ").append(commentId)
                    .append(" THEN likeCount + ").append(delta).append(" ");
            ids.add(commentId);
        });
        caseSql.append("END");

        wrapper.setSql("likeCount = " + caseSql).in("id", ids);
        boolean updated = commentService.update(wrapper);
        ThrowUtils.throwIf(!updated, ErrorCode.OPERATION_ERROR, "定时更新点赞数失败");

        log.info("syncCommentLikeCountToDB 完成，更新 {} 条评论", ids.size());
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
        commonCacheManager.increment(
                CommonCacheManager.CACHE_COMMENT_LIKE_DELTA,
                commentId.toString(),
                KEY_TTL.toHours(),
                TimeUnit.HOURS
        );
    }

    private void decrementCommentLikeCount(Long commentId) {
        commonCacheManager.decrement(
                CommonCacheManager.CACHE_COMMENT_LIKE_DELTA,
                commentId.toString(),
                KEY_TTL.toHours(),
                TimeUnit.HOURS
        );
    }
}




