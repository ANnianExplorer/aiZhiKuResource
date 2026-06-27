package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentDeleteRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Comment;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.CommentVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin.CommentAdminVO;
import jakarta.servlet.http.HttpServletRequest;

/**
* @author yzh
* @description 针对表【comment(评论表（逻辑删除）)】的数据库操作Service
* @createDate 2026-06-23 15:45:42
*/
public interface CommentService extends IService<Comment> {
    // ── 用户端 ──
    /**
     * 发表评论
     *
     * @param userId 用户ID
     * @param request 评论请求对象，包含资源ID、评论内容、父评论ID等信息
     * @return 评论信息，包含评论ID等详细信息
     */
    CommentVO addComment(Long userId, CommentAddRequest request, HttpServletRequest httpRequest);

    /**
     * 编辑评论
     * @param userId 用户ID
     * @param request 评论更新请求对象，包含评论ID、更新后的评论内容等
     */
    void updateComment(Long userId, CommentUpdateRequest request);

    /**
     * 删除评论
     * @param userId 用户ID
     * @param request 评论删除请求对象，包含评论ID等信息
     */
    void deleteComment(Long userId, CommentDeleteRequest request);

    /**
     * 评论列表（一级评论，分页） — 用户端
     * @param request 评论查询请求对象，包含资源ID、分页信息等
     * @param userId 用户ID（可选），用于标识当前用户，以便返回是否点赞等个性化信息
     * @return 评论列表，包含评论内容、评论者信息、点赞数、是否点赞等信息
     */
    Page<CommentVO> getComments(CommentQueryRequest request, Long userId);

    /**
     * 回复列表（子评论，分页） — 用户端
     * @param request 评论查询请求对象，包含资源ID、分页信息、父评论ID等
     * @param userId 用户ID（可选），用于标识当前用户，以便返回是否点赞等个性化信息
     * @return 回复列表，包含评论内容、评论者信息、点赞数、是否点赞等信息
     */
    Page<CommentVO> getReplies(CommentQueryRequest request, Long userId);

    /**
     * 我的评论列表 — 用户端
     * @param userId 用户ID
     * @param request 评论查询请求对象，包含分页信息等
     * @return 评论列表，包含评论内容、评论者信息、点赞数、是否点赞等信息
     */
    Page<CommentVO> getMyComments(Long userId, CommentQueryRequest request);

    // ── 管理端 ──
    /**
     * 评论列表 — 管理端（含审核信息）
     * @param request 评论查询请求对象，包含资源ID、分页信息、审核状态等过滤条件
     * @return 评论列表，包含评论内容、评论者信息、审核状态、审核信息等详细信息
     */
    Page<CommentAdminVO> getCommentsForAdmin(CommentQueryRequest request);

    /**
     * 审核评论
     */
    void reviewComment(Long commentId, Integer status, String reviewMessage, Long reviewerId);

    // ── 定时任务 ──
    /**
     * 定时校准 replyCount
     */
    void syncReplyCount();

    /**
     * 定时计算 hotScore
     */
    void updateHotScore();

    QueryWrapper<Comment> getQueryWrapper(CommentQueryRequest request);
}
