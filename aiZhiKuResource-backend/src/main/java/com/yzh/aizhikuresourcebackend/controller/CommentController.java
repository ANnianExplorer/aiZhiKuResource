package com.yzh.aizhikuresourcebackend.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.*;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.CommentVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.MyCommentVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.CommentService;
import com.yzh.aizhikuresourcebackend.utils.IpUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户评论接口
 *
 * @author yzh
 * @since 2026/6/27
 **/
@RestController
@RequestMapping("/comment/user")
@Slf4j
public class CommentController {

    @Resource
    private CommentService commentService;

    /**
     * 新增评论
     */
    @PostMapping("/add")
    public BaseResponse<CommentVO> addComment(@RequestBody CommentAddRequest request, HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        String ip = IpUtils.getClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        CommentVO commentVO = commentService.addComment(UserContext.getUserId(), request, ip, userAgent);
        return ResultUtils.success(commentVO);
    }

    /**
     * 编辑评论
     */
    @PostMapping("/edit")
    public BaseResponse<Boolean> editComment(@RequestBody CommentUpdateRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        commentService.updateComment(UserContext.getUserId(), request);
        return ResultUtils.success(true);
    }

    /**
     * 删除评论
     */
    @PostMapping("/delete")
    public BaseResponse<Boolean> deleteComment(@RequestBody CommentDeleteRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        commentService.deleteComment(UserContext.getUserId(), request);
        return ResultUtils.success(true);
    }

    /**
     * 获取评论列表
     */
    @PostMapping("/list")
    public BaseResponse<Page<CommentVO>> getComments(@RequestBody CommentQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Page<CommentVO> commentPage = commentService.getComments(request, UserContext.getUserId());
        return ResultUtils.success(commentPage);
    }

    /**
     * 获取我的评论列表
     */
    @PostMapping("/myList")
    public BaseResponse<Page<MyCommentVO>> getMyComments(@RequestBody MyCommentQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Page<MyCommentVO> commentPage = commentService.getMyComments(UserContext.getUserId(), request);
        return ResultUtils.success(commentPage);
    }
}
