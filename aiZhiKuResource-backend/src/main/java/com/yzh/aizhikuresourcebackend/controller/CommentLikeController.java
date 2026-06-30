package com.yzh.aizhikuresourcebackend.controller;

import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.comment.CommentLikeRequest;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.CommentLikeService;
import com.yzh.aizhikuresourcebackend.utils.IpUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户评论点赞接口
 *
 * @author yzh
 * @since 2026/6/27
 **/
@RestController
@RequestMapping("/commentLike")
@Slf4j
public class CommentLikeController {

    @Resource
    private CommentLikeService commentLikeService;

    /**
     * 新增评论
     */
    @PostMapping("/like")
    public BaseResponse<Boolean> toggleCommentLike(@RequestBody CommentLikeRequest request, HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        String ip = IpUtils.getClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        boolean liked = commentLikeService.toggleCommentLike(UserContext.getUserId(), request, ip, userAgent);
        return ResultUtils.success(liked);
    }

}
