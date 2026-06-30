package com.yzh.aizhikuresourcebackend.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.*;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.InteractionStatusVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikerVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.MyFavoriteVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.MyLikeVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.ResourceInteractionService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.utils.IpUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

/**
 * 资源互动接口（用户端）
 * 包括：点赞、收藏、查看点赞/收藏列表等
 *
 * @author yzh
 * @since 2026/6/24
 */
@RestController
@RequestMapping("/interaction")
public class ResourceInteractionController {

    @Resource
    private ResourceInteractionService resourceInteractionService;

    @Resource
    private UserService userService;

    /**
     * 点赞/取消点赞
     *
     * @param request     点赞请求参数
     * @param httpRequest HTTP 请求
     * @return 是否点赞成功（true=点赞，false=取消点赞）
     */
    @PostMapping("/like")
    public BaseResponse<Boolean> toggleLike(@RequestBody InteractionLikeRequest request, HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        String ip = IpUtils.getClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        boolean result = resourceInteractionService.toggleLike(userId, request, ip, userAgent);
        return ResultUtils.success(result);
    }

    /**
     * 收藏/取消收藏
     *
     * @param request     收藏请求参数
     * @param httpRequest HTTP 请求
     * @return 是否收藏成功（true=收藏，false=取消收藏）
     */
    @PostMapping("/favorite")
    public BaseResponse<Boolean> toggleFavorite(@RequestBody InteractionFavoriteRequest request,
                                                HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        String ip = IpUtils.getClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        boolean result = resourceInteractionService.toggleFavorite(userId, request, ip, userAgent);
        return ResultUtils.success(result);
    }

    /**
     * 查询当前用户对某资源的互动状态（是否点赞/收藏，以及总数）
     *
     * @param targetType 资源类型
     * @param targetId   资源ID
     * @param httpRequest HTTP 请求
     * @return 互动状态信息
     */
    @GetMapping("/status")
    public BaseResponse<InteractionStatusVO> getStatus(@RequestParam String targetType,
                                                        @RequestParam Long targetId,
                                                        HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(targetType == null || targetId == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        InteractionStatusRequest request = new InteractionStatusRequest();
        request.setTargetType(targetType);
        request.setTargetId(targetId);
        InteractionStatusVO statusVO = resourceInteractionService.getStatus(userId, request);
        return ResultUtils.success(statusVO);
    }

    /**
     * 我的点赞历史（分页）
     *
     * @param request     查询请求参数
     * @param httpRequest HTTP 请求
     * @return 点赞历史列表
     */
    @PostMapping("/my/likes")
    public BaseResponse<Page<MyLikeVO>> getMyLikes(@RequestBody MyLikeQueryRequest request,
                                                    HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        Page<MyLikeVO> page = resourceInteractionService.getMyLikes(userId, request);
        return ResultUtils.success(page);
    }

    /**
     * 我的收藏列表（分页）
     *
     * @param request     查询请求参数
     * @param httpRequest HTTP 请求
     * @return 收藏列表
     */
    @PostMapping("/my/favorites")
    public BaseResponse<Page<MyFavoriteVO>> getMyFavorites(@RequestBody MyFavoriteQueryRequest request,
                                                            HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        Page<MyFavoriteVO> page = resourceInteractionService.getMyFavorites(userId, request);
        return ResultUtils.success(page);
    }

    /**
     * 查看谁赞了某资源（分页，仅资源作者可查看）
     *
     * @param request     查询请求参数
     * @param httpRequest HTTP 请求
     * @return 点赞用户列表
     */
    @PostMapping("/likers")
    public BaseResponse<Page<LikerVO>> getLikers(@RequestBody LikerQueryRequest request,
                                                  HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        Page<LikerVO> page = resourceInteractionService.getLikers(userId, request);
        return ResultUtils.success(page);
    }
}