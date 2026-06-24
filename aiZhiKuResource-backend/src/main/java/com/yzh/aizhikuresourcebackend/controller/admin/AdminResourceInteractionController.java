package com.yzh.aizhikuresourcebackend.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.*;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.*;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.ResourceInteractionService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 资源互动管理接口（管理员端）
 * 包括：互动统计、热门资源、互动趋势、互动记录等
 *
 * @author yzh
 * @since 2026/6/24
 */
@RestController
@RequestMapping("/admin/interaction")
public class AdminResourceInteractionController {

    @Resource
    private ResourceInteractionService resourceInteractionService;

    /**
     * 获取单个资源的互动统计信息
     *
     * @param request 获取请求参数
     * @return 资源互动统计信息
     */
    @PostMapping("/stats")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<ResourceInteractionStatsVO> getResourceStats(@RequestBody InteractionStatusRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        ResourceInteractionStatsVO statsVO = resourceInteractionService.getResourceStats(request);
        return ResultUtils.success(statsVO);
    }

    /**
     * 资源互动统计分页列表（支持排序）
     *
     * @param request 查询请求参数
     * @return 资源互动统计分页列表
     */
    @PostMapping("/stats/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<ResourceInteractionStatsVO>> getResourceStatsPage(@RequestBody InteractionQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Page<ResourceInteractionStatsVO> page = resourceInteractionService.getResourceStatsPage(request);
        return ResultUtils.success(page);
    }

    /**
     * 热门资源 Top N 排行榜
     *
     * @param request 查询请求参数
     * @return 热门资源排行榜列表
     */
    @PostMapping("/top")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<AdminTopResourceVO>> getTopResources(@RequestBody TopResourceRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        List<AdminTopResourceVO> list = resourceInteractionService.getTopResources(request);
        return ResultUtils.success(list);
    }

    /**
     * 互动趋势（按天聚合）
     *
     * @param request 查询请求参数
     * @return 互动趋势列表
     */
    @PostMapping("/trend")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<AdminRITrendVO>> getInteractionTrend(@RequestBody InteractionTrendRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        List<AdminRITrendVO> list = resourceInteractionService.getInteractionTrend(request);
        return ResultUtils.success(list);
    }

    /**
     * 互动记录列表（含来源信息，排查刷量）
     *
     * @param request 查询请求参数
     * @return 互动记录分页列表
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<AdminInteractionVO>> getInteractionList(@RequestBody InteractionQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Page<AdminInteractionVO> page = resourceInteractionService.getInteractionList(request);
        return ResultUtils.success(page);
    }

    /**
     * 手动同步互动计数到 DB（从 Redis 同步）
     *
     * @return 是否同步成功
     */
    @PostMapping("/sync")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> syncInteractionCount() {
        resourceInteractionService.syncInteractionCount();
        return ResultUtils.success(true);
    }
}