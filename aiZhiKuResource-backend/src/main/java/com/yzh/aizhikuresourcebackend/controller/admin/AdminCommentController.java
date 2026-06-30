package com.yzh.aizhikuresourcebackend.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentReviewRequest;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin.CommentAdminVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.CommentLikeService;
import com.yzh.aizhikuresourcebackend.service.CommentService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端 评论接口
 *
 * @author yzh
 * @since 2026/6/29
 **/
@RestController
@RequestMapping("/comment/admin")
@Slf4j
public class AdminCommentController {

    @Resource
    private CommentService commentService;

    @Resource
    private CommentLikeService commentLikeService;

    /**
     * 审核评论
     */
    @PostMapping("/review")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> reviewComment(@RequestBody CommentReviewRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        commentService.reviewComment(UserContext.getUserId(), request);
        return ResultUtils.success(true);
    }

    /**
     * 获取评论列表
     */
    @PostMapping("/list")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<CommentAdminVO>> getComments(@RequestBody CommentQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Page<CommentAdminVO> commentPage = commentService.getCommentsForAdmin(request);
        return ResultUtils.success(commentPage);
    }

    /**
     * 同步评论回复数
     */
    @PostMapping("/syncReplyCount")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> syncReplyCount() {
        commentService.syncReplyCount();
        return ResultUtils.success(true);
    }

    /**
     * 更新评论 点赞 数
     */
    @PostMapping("/updateLikeCount")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateLikeCount() {
        commentLikeService.syncCommentLikeCountToDB();
        return ResultUtils.success(true);
    }
}
