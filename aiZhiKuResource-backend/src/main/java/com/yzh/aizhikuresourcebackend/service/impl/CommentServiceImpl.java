package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Comment;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.CommentVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.MyCommentVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin.CommentAdminVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.mapper.CommentMapper;
import com.yzh.aizhikuresourcebackend.service.CommentLikeService;
import com.yzh.aizhikuresourcebackend.service.CommentService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.utils.IpUtils;
import com.yzh.aizhikuresourcebackend.utils.JsonUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【comment(评论表（逻辑删除）)】的数据库操作Service实现
 * @createDate 2026-06-23 15:45:42
 */
@Service
@Slf4j
public class CommentServiceImpl extends ServiceImpl<CommentMapper, Comment> implements CommentService {

    @Resource
    private UserService userService;

    @Resource
    private ResourceRouter resourceRouter;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    @Lazy
    private CommentLikeService commentLikeService;

    /**
     * 发表评论
     *
     * @param userId  用户 ID
     * @param request 评论请求对象，包含资源ID、评论内容、父评论ID等信息
     * @return 评论信息，包含评论ID等详细信息
     */
    @Override
    @Transactional
    public CommentVO addComment(Long userId, CommentAddRequest request, HttpServletRequest httpRequest) {
        // 1. 校验用户 是否 合理
        validateFormUser(userId, false, null);

        // 2. 校验参数
        String targetType = request.getTargetType();
        Long targetId = request.getTargetId();
        String content = request.getContent();
        String contentFormat = request.getContentFormat();
        //List<String> images = request.getImages(); // 允许为空，暂时不支持评论是图片
        Long parentId = request.getParentId();
        Long replyToUserId = request.getReplyToUserId();
        Long replyToCommentId = request.getReplyToCommentId();
        ThrowUtils.throwIf(targetType == null || targetId == null, ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(content == null || content.length() > 100, ErrorCode.PARAMS_ERROR, "评论内容不能为空且长度不超过100");

        // 3. 校验资源是否存在
        ResourceInfo resourceInfo = resourceRouter.getResourceInfo(targetType, targetId);
        ThrowUtils.throwIf(resourceInfo == null, ErrorCode.NOT_FOUND_ERROR, "资源不存在");

        Comment comment = new Comment();
        comment.setTargetType(targetType);
        comment.setTargetId(targetId);
        comment.setUserId(userId);
        comment.setContent(content);
        comment.setContentFormat(contentFormat != null ? contentFormat : "text");
        // 评论附图（最多3张）
        if (request.getImages() != null && !request.getImages().isEmpty()) {
            ThrowUtils.throwIf(request.getImages().size() > 3, ErrorCode.PARAMS_ERROR, "最多上传3张图片");
            comment.setImages(JsonUtils.toJson(request.getImages()));
        }

        // 4. 设置父评论和回复信息
        // 看看是否有父级
        if (parentId != null) {
            Comment parentComment = this.getById(parentId);// 校验父评论是否存在
            ThrowUtils.throwIf(parentComment == null, ErrorCode.NOT_FOUND_ERROR, "父评论不存在");

            // 父级评论存在
            // 要设置 最大深度，默认为 2 层 depth = 2
            int newPath = parentComment.getDepth() + 1;
            if (newPath > 2) {
                // 超过最大深度
                // 强制平铺到 顶层（父级）
                comment.setParentId(parentComment.getParentId() != null ? parentComment.getParentId() : parentComment.getId());
                comment.setDepth(1);
                comment.setReplyToCommentId(replyToCommentId != null ? replyToCommentId : parentComment.getId());
                comment.setReplyToUserId(replyToUserId != null ? replyToUserId : parentComment.getUserId());
            } else {
                // 没有超过最大深度，正常设置
                comment.setParentId(parentComment.getId());
                comment.setDepth(newPath);
                comment.setReplyToCommentId(replyToCommentId != null ? replyToCommentId : parentComment.getId());
                comment.setReplyToUserId(replyToUserId != null ? replyToUserId : parentComment.getUserId());
            }
            comment.setRootId(parentComment.getRootId() != null ? parentComment.getRootId() : parentComment.getId());
            // 更新父级评论的回复数
            parentComment.setReplyCount(parentComment.getReplyCount() + 1);
            boolean b = this.updateById(parentComment);
            ThrowUtils.throwIf(!b, ErrorCode.SYSTEM_ERROR, "更新父级评论回复失败");
        } else {
            // 没有父级评论，则该评论设置为根评论
            comment.setDepth(0);
            // 顶级评论设置 rootId 为自身 ID
            if (comment.getParentId() == null) {
                comment.setRootId(comment.getId());
            }
        }
        // 来源信息
        comment.setSource("web");
        comment.setIp(IpUtils.getClientIp(httpRequest));
        comment.setUserAgent(httpRequest.getHeader("User-Agent"));

        // 默认状态
        comment.setLikeCount(0);
        comment.setReplyCount(0);
        comment.setIsTop(0);
        comment.setIsFeatured(0);
        comment.setIsEdited(0);
        comment.setEditCount(0);
        comment.setReportCount(0);
        comment.setHotScore(0L);

        // 审核
        comment.setStatus(1); // todo 目前 还没有审核功能 暂时默认是审核通过的，后续引入了审核功能和通知功能就会改正

        boolean save = this.save(comment);
        ThrowUtils.throwIf(!save, ErrorCode.SYSTEM_ERROR, "保存评论失败");

        log.info("发表评论: userId={}, targetType={}, targetId={}, commentId={}",
                userId, request.getTargetType(), request.getTargetId(), comment.getId());

        return convertToVO(comment);
    }

    /**
     * 更新评论 2 分钟内 只能编辑一次
     *
     * @param userId  用户 ID
     * @param request 更新评论请求对象，包含评论ID、内容等信息
     */
    @Override
    @Transactional
    public void updateComment(Long userId, CommentUpdateRequest request) {
        // 校验参数
        Long commentId = request.getId();
        String content = request.getContent();
        Comment comment = this.getById(commentId);
        ThrowUtils.throwIf(comment == null, ErrorCode.NOT_FOUND_ERROR, "评论不存在");
        // 校验用户
        validateFormUser(userId, true, comment);
        // 编辑时间窗口：15 分钟
        long minutesSinceCreate = Duration.between(comment.getCreateTime().toInstant(), Instant.now()).toMinutes();
        if (minutesSinceCreate > 2) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "评论发表超过2分钟，不可编辑");
        }
        if (comment.getIsEdited() == 1 && comment.getEditCount() >= 1) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "评论已编辑过，不能再次编辑");
        }
        comment.setContent(content != null ? content : comment.getContent());
        comment.setIsEdited(1);
        comment.setEditCount(comment.getEditCount() + 1);
        comment.setEditTime(new Date());
        boolean update = this.updateById(comment);
        ThrowUtils.throwIf(!update, ErrorCode.SYSTEM_ERROR, "更新评论失败");
        log.info("更新评论: userId={}, commentId={}", userId, commentId);
    }

    /**
     * 删除评论
     *
     * @param userId  用户ID
     * @param request 删除评论请求对象，包含评论ID等信息
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteComment(Long userId, CommentDeleteRequest request) {
        // 1. 参数校验
        Long id = request.getId();
        Comment comment = this.getById(id);
        ThrowUtils.throwIf(comment == null, ErrorCode.NOT_FOUND_ERROR, "评论不存在");
        // 2. 校验用户
        validateFormUser(userId, true, comment);
        // 3. 删除评论
        // 和 添加 评论类似，删除评论也需要处理父评论的回复数，同时还有子评论的删除
        // 3.1 如果是根评论，没有父级评论
        Long parentId = comment.getParentId();
        // 先查他的所有子层评论
        // 因为嵌套层，所以子层的子层也要删除，所以这里抽象一个私有方法
        deleteChildrenComments(comment);
        boolean delete = this.removeById(comment);
        ThrowUtils.throwIf(!delete, ErrorCode.SYSTEM_ERROR, "删除评论失败");
        log.info("删除根评论: userId={}, commentId={}", userId, id);
        if (parentId != null) {
            // 3.2 如果是子评论，有父级评论
            Comment parentComment = this.getById(parentId);
            ThrowUtils.throwIf(parentComment == null, ErrorCode.NOT_FOUND_ERROR, "父评论不存在");
            // 3.3 父评论的回复数减 1
            if (parentComment.getReplyCount() > 0)
                parentComment.setReplyCount(parentComment.getReplyCount() - 1);
            boolean update = this.updateById(parentComment);
            ThrowUtils.throwIf(!update, ErrorCode.SYSTEM_ERROR, "更新父评论回复数失败");
            log.info("删除子评论: userId={}, commentId={}, parentCommentId={}", userId, id, parentId);
        }
    }

    /**
     * 删除所有的子评论
     *
     * @param comment 父评论
     */
    private void deleteChildrenComments(Comment comment) {
        // 一次性查出来所有的子层id
        // 因为有 rootId，所以这里用 rootId，直接查出来整个树
        LambdaQueryWrapper<Comment> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper
                .eq(Comment::getRootId, comment.getId())
                // 排除自己
                .ne(Comment::getId, comment.getId());
        List<Comment> commentList = this.list(queryWrapper);
        if (commentList == null || commentList.isEmpty()) {
            log.info("没有子评论");
            return;
        }
        try {
            // 事务处理
            this.removeBatchByIds(commentList.stream().map(Comment::getId).toList());
        } catch (DataAccessException e) {
            log.error("删除子评论失败: {}", e.getMessage());
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "删除子评论失败");
        }
    }

    /**
     * 获取评论列表
     *
     * @param request 查询参数
     * @param userId  用户ID
     * @return 评论列表
     */
    @Override
    public Page<CommentVO> getComments(CommentQueryRequest request, Long userId) {
        Long parentId = request.getParentId();
        Long rootId = request.getRootId();
        String content = request.getContent();
        String targetType = request.getTargetType();
        Long targetId = request.getTargetId();
        Long commentUserId = request.getCommentUserId();

        // 1. 校验资源
        ThrowUtils.throwIf(targetType == null || targetId == null, ErrorCode.PARAMS_ERROR, "资源类型和资源ID不能为空");
        ResourceInfo resourceInfo = resourceRouter.getResourceInfo(targetType, targetId);
        ThrowUtils.throwIf(resourceInfo == null, ErrorCode.NOT_FOUND_ERROR, "资源不存在");

        // 2. 校验用户
        validateFormUser(userId, false, null);// 可以查看，所以 comment 可以为 null

        // 3. 构建查询条件
        LambdaQueryWrapper<Comment> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(Comment::getTargetType, targetType)
                .eq(Comment::getTargetId, targetId)
                // rootId 不为空：查整棵回复树的所有后代
                // parentId 不为空：查指定父级的直接子评论（兼容旧逻辑）
                // 都为空：查顶级评论（parentId IS NULL）
                .and(wrapper -> {
                    if (rootId != null) {
                        wrapper.eq(Comment::getRootId, rootId)
                                .isNotNull(Comment::getParentId);
                    } else if (parentId != null) {
                        wrapper.eq(Comment::getParentId, parentId);
                    } else {
                        wrapper.isNull(Comment::getParentId);
                    }
                })
                .eq(commentUserId != null, Comment::getUserId, commentUserId)
                .eq(Comment::getStatus, 1)
                .like(StrUtil.isNotBlank(content), Comment::getContent, content)
                .orderByDesc(Comment::getIsTop)
                .orderByDesc(Comment::getCreateTime);

        // 4. 分页查询
        Page<Comment> page = this.page(new Page<>(request.getCurrent(), request.getPageSize()), queryWrapper);

        // 5. 批量查询评论
        List<Comment> commentList = page.getRecords();

        // 5.1 批量查询评论用户id
        Set<Long> commentUserIds = commentList.stream()
                .map(Comment::getUserId)
                .collect(Collectors.toSet());

        // 5.2 封装 Map<Long, UserVO>，key 为 userId，value 为 UserVO
        // 记录 评论用户信息到 Map 中，方便后续填充评论用户信息
        Map<Long, UserVO> userVOMap;
        if (!commentUserIds.isEmpty()) {
            userVOMap = userService.listByIds(commentUserIds)
                    .stream()
                    .map(user -> {
                        UserVO userVO = new UserVO();
                        BeanUtils.copyProperties(user, userVO);
                        return userVO;
                    })
                    .collect(Collectors.toMap(UserVO::getId, userVO -> userVO));
        } else {
            userVOMap = new HashMap<>();
        }
        // 5.3 批量查询评论id，获取当前用户对这些评论的点赞状态
        Set<Long> commentIds = commentList
                .stream()
                .map(Comment::getId)
                .collect(Collectors.toSet());
        Set<Long> commentLikeIds = commentLikeService.batchGetCommentLikeSatus(userId, commentIds);
        // 5.4 批量读取 Redis 中的点赞增量
        Map<Long, Integer> redisLikeDeltas = commentLikeService.batchGetRedisLikeDeltas(commentIds);

        // 6. 子评论查询时，批量填充 replyToUserName（被回复用户名称）
        Map<Long, String> replyToUserNameMap = new HashMap<>();
        if (parentId != null || rootId != null) {
            // 6.1 批量查询被回复用户id
            Set<Long> replyToUserIds = commentList.stream()
                    .map(Comment::getReplyToUserId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            if (!replyToUserIds.isEmpty()) {
                // 6.2 批量查询被回复用户名称
                replyToUserNameMap = userService.listByIds(replyToUserIds)
                        .stream()
                        .collect(Collectors.toMap(User::getId, User::getUserName));
            }
        }

        // 7. 构建 VO
        Page<CommentVO> commentVOPage = new Page<>(request.getCurrent(), request.getPageSize(), page.getTotal());
        final Map<Long, String> finalReplyToNameMap = replyToUserNameMap;
        commentVOPage.setRecords(
                commentList
                        .stream()
                        .map(comment -> {
                            // 填充评论信息
                            CommentVO commentVO = convertToVO(comment);
                            commentVO.setTargetTitle(resourceInfo.getTitle());
                            commentVO.setTargetThumbnail(resourceInfo.getThumbnail());
                            if (userVOMap.containsKey(comment.getUserId())) {
                                // 填充评论用户信息
                                UserVO userVO = userVOMap.get(comment.getUserId());
                                commentVO.setUserName(userVO.getUserName());
                                commentVO.setUserAvatar(userVO.getUserAvatar());
                            }
                            // 填充点赞状态和点赞数
                            commentVO.setLiked(commentLikeIds.contains(comment.getId()));
                            // 合并 DB 基础值 + Redis 增量
                            int dbCount = comment.getLikeCount() != null ? comment.getLikeCount() : 0;
                            int redisDelta = redisLikeDeltas.getOrDefault(comment.getId(), 0);
                            commentVO.setLikeCount(Math.max(0, dbCount + redisDelta));
                            if (parentId != null || rootId != null) {
                                // 子评论：填充被回复用户名称，不查孙回复
                                String replyToName = finalReplyToNameMap.get(comment.getReplyToUserId());
                                if (replyToName != null) {
                                    commentVO.setReplyToUserName(replyToName);
                                }
                            } else {
                                // 顶级评论：填充初始子回复
                                commentVO.setReplies(getTopReplies(comment.getId(), 3, userId));
                            }
                            return commentVO;
                        })
                        .collect(Collectors.toList())
        );
        return commentVOPage;
    }

//    @Override
//    public Page<CommentVO> getReplies(CommentQueryRequest request, Long userId) {
//        return null;
//    }

    /**
     * 获取当前用户的评论
     *
     * @param userId  用户ID
     * @param request 评论查询请求对象，包含分页信息等
     * @return 评论分页结果
     */
    @Override
    public Page<MyCommentVO> getMyComments(Long userId, MyCommentQueryRequest request) {
        // 1. 查询当前用户的评论（targetType、startTime、endTime 可选）
        LambdaQueryWrapper<Comment> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(Comment::getUserId, userId)
                .eq(StrUtil.isNotBlank(request.getTargetType()), Comment::getTargetType, request.getTargetType())
                .ge(request.getStartTime() != null, Comment::getCreateTime, request.getStartTime())
                .le(request.getEndTime() != null, Comment::getCreateTime, request.getEndTime())
                .orderByDesc(Comment::getCreateTime);
        Page<Comment> page = baseMapper.selectPage(new Page<>(request.getCurrent(), request.getPageSize()), queryWrapper);
        List<Comment> commentList = page.getRecords();
        if (commentList.isEmpty()) {
            return new Page<>(request.getCurrent(), request.getPageSize(), 0);
        }

        // 2. 批量查询回复目标用户名称
        Set<Long> replyToUserIds = commentList.stream()
                .map(Comment::getReplyToUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> replyToNameMap = new HashMap<>();
        if (!replyToUserIds.isEmpty()) {
            replyToNameMap = userService.listByIds(replyToUserIds)
                    .stream().collect(Collectors.toMap(User::getId, User::getUserName));
        }

        // 3. 转为 VO
        Page<MyCommentVO> commentVOPage = new Page<>(request.getCurrent(), request.getPageSize(), page.getTotal());
        final Map<Long, String> finalReplyToNameMap = replyToNameMap;
        commentVOPage.setRecords(
                commentList.stream().map(comment -> {
                    MyCommentVO vo = new MyCommentVO();
                    BeanUtils.copyProperties(comment, vo);
                    if (comment.getReplyToUserId() != null) {
                        vo.setReplyToUserName(finalReplyToNameMap.get(comment.getReplyToUserId()));
                    }
                    return vo;
                }).collect(Collectors.toList())
        );
        return commentVOPage;
    }

    // ======================== 管理端 ==============================

    /**
     * 获取评论列表（管理端）
     *
     * @param request 评论查询请求对象，包含资源ID、分页信息、审核状态等过滤条件
     * @return 评论分页结果
     */
    @Override
    public Page<CommentAdminVO> getCommentsForAdmin(CommentQueryRequest request) {
        QueryWrapper<Comment> queryWrapper = getQueryWrapper(request);
        Page<Comment> page = baseMapper.selectPage(new Page<>(request.getCurrent(), request.getPageSize()), queryWrapper);

        List<Comment> commentList = page.getRecords();
        if (commentList.isEmpty()) return new Page<>(request.getCurrent(), request.getPageSize(), 0);

        // 1. 批量查询用户信息
        Set<Long> userIds = commentList.stream().map(Comment::getUserId).collect(Collectors.toSet());
        Map<Long, UserVO> userMap = userService.listByIds(userIds)
                .stream()
                .map(user -> {
                    UserVO vo = new UserVO();
                    BeanUtils.copyProperties(user, vo);
                    return vo;
                })
                .collect(Collectors.toMap(UserVO::getId, vo -> vo));
        // 2. 查询资源信息
        Set<Long> targetIds = commentList.stream().map(Comment::getTargetId).collect(Collectors.toSet());
        if (targetIds.isEmpty()) return new Page<>(request.getCurrent(), request.getPageSize(), 0);
        Map<Long, ResourceInfo> resourceMap = resourceRouter.getResourceInfoBatch(request.getTargetType(), targetIds);

        // 3. 转为 VO
        Page<CommentAdminVO> commentVOPage = new Page<>(request.getCurrent(), request.getPageSize(), page.getTotal());
        commentVOPage.setRecords(
                commentList.stream().map(comment -> {
                    CommentAdminVO commentVO = new CommentAdminVO();
                    BeanUtils.copyProperties(comment, commentVO);
                    if (userMap.containsKey(comment.getUserId())) {
                        UserVO userVO = userMap.get(comment.getUserId());
                        commentVO.setUserName(userVO.getUserName());
                        commentVO.setUserAvatar(userVO.getUserAvatar());
                    }
                    if (resourceMap.containsKey(comment.getTargetId())) {
                        ResourceInfo resourceInfo = resourceMap.get(comment.getTargetId());
                        commentVO.setTargetTitle(resourceInfo.getTitle());
                        commentVO.setTargetThumbnail(resourceInfo.getThumbnail());
                    }
                    return commentVO;
                }).collect(Collectors.toList())
        );

        return commentVOPage;
    }

    /**
     * 审核评论（管理端）
     *
     * @param userId  用户ID
     * @param request 评论审核请求对象，包含评论ID、审核状态、审核信息等
     */
    @Transactional
    @Override
    public void reviewComment(Long userId, CommentReviewRequest request) {
        Long commentId = request.getCommentId();
        Integer status = request.getStatus();
        String reviewMessage = request.getReviewMessage();
        ThrowUtils.throwIf(commentId == null || status == null, ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(reviewMessage == null, ErrorCode.PARAMS_ERROR, "审核信息不能为空");

        // 1. 获取评论
        Comment comment = this.getById(commentId);
        ThrowUtils.throwIf(comment == null, ErrorCode.NOT_FOUND_ERROR, "评论不存在");

        // 2. 校验权限
        ThrowUtils.throwIf(!userId.equals(comment.getUserId()) && !userService.isAdmin(userService.getById(userId)), ErrorCode.NO_AUTH_ERROR);

        // 3. 更新评论审核状态
        comment.setStatus(status);
        comment.setReviewMessage(reviewMessage);
        comment.setReviewerId(userId);
        comment.setReviewTime(new Date());

        // 4. 更新
        boolean update = this.updateById(comment);
        ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "审核失败");

        // 5. 同步回复数
        this.syncReplyCount();
    }

    /**
     * 同步回复数（管理端）
     */
    @Override
    @Scheduled(fixedRate = 86400000) // 1天
    @Transactional
    public void syncReplyCount() {
        List<Comment> commentList = this.list();
        if (commentList.isEmpty()) return;
        List<Comment> updateCountComentList = new ArrayList<>();
        List<Map<String, Object>> countMaps = this.baseMapper.selectMaps(
                new QueryWrapper<Comment>()
                        .select("parentId", "count(*) as total")
                        .isNotNull("parentId")
                        .groupBy("parentId")
        );
        Map<Long, Long> replyCountMap = countMaps.stream()
                .filter(m -> m.get("parentId") != null)
                .collect(Collectors.toMap(
                        m -> Long.parseLong(m.get("parentId").toString()),
                        m -> Long.parseLong(m.get("total").toString())
                ));

        commentList.forEach(comment -> {
            Long newReplyCount = replyCountMap.getOrDefault(comment.getId(), 0L);
            if (newReplyCount != comment.getReplyCount().longValue()) {
                updateCountComentList.add(comment);
                comment.setReplyCount(newReplyCount.intValue());
            }
        });
        if (CollUtil.isNotEmpty(updateCountComentList)) {
            try {
                this.updateBatchById(updateCountComentList);
                log.info("更新回复数成功：{}", updateCountComentList);
            } catch (Exception e) {
                log.error("更新回复数失败：{}", updateCountComentList);
            }
        }
    }

    // todo 后续统一做
    @Override
    public void updateHotScore() {

    }

    /**
     * 评论查询条件构建（用户端 + 管理端共用）
     */
    @Override
    public QueryWrapper<Comment> getQueryWrapper(CommentQueryRequest request) {
        QueryWrapper<Comment> queryWrapper = new QueryWrapper<>();
        if (request == null) return queryWrapper;
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getId()), "id", request.getId());
        queryWrapper.like(StrUtil.isNotBlank(request.getContent()), "content", request.getContent());
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getParentId()), "parentId", request.getParentId());
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getRootId()), "rootId", request.getRootId());
        queryWrapper.eq(StrUtil.isNotBlank(request.getTargetType()), "targetType", request.getTargetType());
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getTargetId()), "targetId", request.getTargetId());
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getCommentUserId()), "userId", request.getCommentUserId());
        queryWrapper.ge(ObjectUtil.isNotEmpty(request.getStartTime()), "createTime", request.getStartTime());
        queryWrapper.lt(ObjectUtil.isNotEmpty(request.getEndTime()), "createTime", request.getEndTime());

        // 审核
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getStatus()), "status", request.getStatus());
        queryWrapper.eq(StrUtil.isNotBlank(request.getReviewMessage()), "reviewMessage", request.getReviewMessage());
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getReviewerId()), "reviewerId", request.getReviewerId());
        queryWrapper.eq(StrUtil.isNotBlank(request.getReviewerName()), "reviewerName", request.getReviewerName());

        // 动态排序
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();
        queryWrapper.orderBy(StrUtil.isNotBlank(sortField), "ascend".equals(sortOrder), sortField);
        return queryWrapper;
    }

    // ===== 内部方法 =====

    /**
     * 获取一批顶级评论的子评论
     *
     * @param parentId 父级评论ID
     * @param limit    数量限制
     * @param userId   用户ID
     * @return 子评论
     */
    private List<CommentVO> getTopReplies(Long parentId, int limit, Long userId) {
        List<Comment> replies = this.list(
                new LambdaQueryWrapper<Comment>()
                        .eq(Comment::getRootId, parentId)
                        .isNotNull(Comment::getParentId)
                        .eq(Comment::getStatus, 1)
                        .orderByAsc(Comment::getCreateTime)
                        .last("LIMIT " + limit)
        );
        if (replies.isEmpty()) return List.of();

        // 批量查用户信息（包括被回复用户）
        Set<Long> replyUserIds = replies.stream().map(Comment::getUserId).collect(Collectors.toSet());
        Set<Long> replyToUserIds = replies.stream()
                .map(Comment::getReplyToUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        replyUserIds.addAll(replyToUserIds);
        Map<Long, UserVO> userMap = userService.listByIds(replyUserIds).stream()
                .map(user -> {
                    UserVO vo = new UserVO();
                    BeanUtils.copyProperties(user, vo);
                    return vo;
                })
                .collect(Collectors.toMap(UserVO::getId, vo -> vo));

        // 批量查点赞状态和 Redis 增量
        Set<Long> replyIds = replies.stream().map(Comment::getId).collect(Collectors.toSet());
        Map<Long, Integer> redisDeltas = commentLikeService.batchGetRedisLikeDeltas(replyIds);
        Set<Long> likedIds = commentLikeService.batchGetCommentLikeSatus(userId, replyIds);

        return replies.stream()
                .map(reply -> {
                    CommentVO vo = convertToVO(reply);
                    // 用户信息
                    UserVO user = userMap.get(reply.getUserId());
                    if (user != null) {
                        vo.setUserName(user.getUserName());
                        vo.setUserAvatar(user.getUserAvatar());
                    }
                    // 被回复用户名称
                    if (reply.getReplyToUserId() != null) {
                        UserVO replyToUser = userMap.get(reply.getReplyToUserId());
                        if (replyToUser != null) {
                            vo.setReplyToUserName(replyToUser.getUserName());
                        }
                    }
                    // 点赞计数
                    int dbCount = reply.getLikeCount() != null ? reply.getLikeCount() : 0;
                    int delta = redisDeltas.getOrDefault(reply.getId(), 0);
                    vo.setLikeCount(Math.max(0, dbCount + delta));
                    vo.setLiked(likedIds.contains(reply.getId()));
                    return vo;
                })
                .collect(Collectors.toList());
    }

    /**
     * 转换为VO
     *
     * @param comment 评论
     * @return 评论VO
     */
    private CommentVO convertToVO(Comment comment) {
        CommentVO vo = new CommentVO();
        BeanUtils.copyProperties(comment, vo);

        if (comment.getImages() != null) {
            vo.setImages(JsonUtils.parseArray((String) comment.getImages(), String.class));
        }

        return vo;
    }

    /**
     * 校验用户信息
     *
     * @param userId 用户ID
     */
    private void validateFormUser(Long userId, boolean notAdd, Comment comment) {
        // 1. 校验用户是否存在
        User user = userService.getById(userId);
        ThrowUtils.throwIf(user == null, ErrorCode.NOT_FOUND_ERROR, "用户不存在");
        // 2. 校验用户是否被封禁
        String userRole = user.getUserRole();
        ThrowUtils.throwIf(userRole.equals(UserEnums.BAN.getValue()), ErrorCode.NO_AUTH_ERROR, "用户无权限");
        // 3. 已经有评论了，校验合法性
        if (notAdd && comment != null) {
            ThrowUtils.throwIf(!comment.getUserId().equals(userId), ErrorCode.NO_AUTH_ERROR, "用户无权限");
        }
    }
}




