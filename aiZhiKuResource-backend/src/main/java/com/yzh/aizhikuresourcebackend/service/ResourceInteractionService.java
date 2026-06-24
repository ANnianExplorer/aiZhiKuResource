package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.*;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInteraction;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.*;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.ResourceInteractionStatsVO;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
* @author yzh
* @description 针对表【resource_interaction(资源互动表（点赞+收藏，物理删除）)】的数据库操作Service
* @createDate 2026-06-23 15:45:42
*/
public interface ResourceInteractionService extends IService<ResourceInteraction> {
    // ── 用户端 ──
    /**
     * 点赞/取消点赞
     * @param userId 用户ID
     * @param request 点赞请求参数
     * @param httpRequest HttpServletRequest对象，用于获取请求信息
     * @return 返回操作是否成功
     */
    boolean toggleLike(Long userId, InteractionLikeRequest request, HttpServletRequest httpRequest);

    /**
     * 收藏/取消收藏
     * @param userId 用户ID
     * @param request 收藏请求参数
     * @param httpRequest HttpServletRequest对象，用于获取请求信息
     * @return 返回操作是否成功
     */
    boolean toggleFavorite(Long userId, InteractionFavoriteRequest request, HttpServletRequest httpRequest);

    /**
     * 查询互动状态
     * @param userId 用户ID
     * @param request 互动状态请求参数
     * @return 返回互动状态信息
     */
    InteractionStatusVO getStatus(Long userId, InteractionStatusRequest request);

    /**
     * 我的点赞历史
     * @param userId 用户ID
     * @param request 点赞历史查询请求参数
     * @return 分页的点赞历史列表
     */
    Page<MyLikeVO> getMyLikes(Long userId, MyLikeQueryRequest request);

    /**
     * 我的收藏列表
     * @param userId 用户ID
     * @param request 收藏列表查询请求参数
     * @return 分页的收藏列表
     */
    Page<MyFavoriteVO> getMyFavorites(Long userId, MyFavoriteQueryRequest request);

    /**
     * 点赞用户列表
     * @param userId 用户ID （资源所属用户ID）
     * @param request 点赞用户查询请求参数
     * @return 分页的点赞用户列表
     */
    Page<LikerVO> getLikers(Long userId, LikerQueryRequest request);

    // ── 管理端 ──
    /**
     * 单个资源互动统计
     *
     * @param request 统计请求参数
     * @return 资源互动统计信息
     */
    ResourceInteractionStatsVO getResourceStats(InteractionStatusRequest request);

    /**
     * 资源互动统计分页列表（支持排序）
     *
     * @param request 统计请求参数
     * @return 分页的资源互动统计列表
     */
    Page<ResourceInteractionStatsVO> getResourceStatsPage(InteractionQueryRequest request);

    /**
     * 热门资源 Top N 排行榜
     *
     * @param request 统计请求参数
     * @return 热门资源排行榜列表
     */
    List<AdminTopResourceVO> getTopResources(TopResourceRequest request);

    /**
     * 互动趋势（按天聚合）
     *
     * @param request 统计请求参数
     * @return 互动趋势列表
     */
    List<AdminRITrendVO> getInteractionTrend(InteractionTrendRequest request);

    /**
     * 互动记录列表（含来源信息，排查刷量）
     *
     * @param request 统计请求参数
     * @return 分页的互动记录列表
     */
    Page<AdminInteractionVO> getInteractionList(InteractionQueryRequest request);

    // ── 定时任务 ──
    /**
     * 定时同步计数到 DB
     */
    void syncInteractionCount();

    /**
     * 获取查询条件
     */
    QueryWrapper<ResourceInteraction> getQueryWrapper(InteractionQueryRequest request);
}
