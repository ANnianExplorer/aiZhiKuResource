package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.InteractionFavoriteRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.InteractionLikeRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.InteractionQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.InteractionStatusRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInteraction;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.InteractionStatusVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikerVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.MyFavoriteVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.MyLikeVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin.InteractionAdminVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin.InteractionTrendVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin.ResourceInteractionStatsVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.comment.admin.TopResourceVO;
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
     */
    Page<MyLikeVO> getMyLikes(Long userId, InteractionQueryRequest request);

    /**
     * 我的收藏列表
     */
    Page<MyFavoriteVO> getMyFavorites(Long userId, InteractionQueryRequest request);

    /**
     * 点赞用户列表
     */
    Page<LikerVO> getLikers(InteractionQueryRequest request);

    // ── 管理端 ──
    /**
     * 单个资源互动统计
     */
    ResourceInteractionStatsVO getResourceStats(InteractionQueryRequest request);

    /**
     * 资源互动统计分页列表（支持排序）
     */
    Page<ResourceInteractionStatsVO> getResourceStatsPage(InteractionQueryRequest request);

    /**
     * 热门资源 Top N 排行榜
     */
    List<TopResourceVO> getTopResources(InteractionQueryRequest request);

    /**
     * 互动趋势（按天聚合）
     */
    List<InteractionTrendVO> getInteractionTrend(InteractionQueryRequest request);

    /**
     * 互动记录列表（含来源信息，排查刷量）
     */
    Page<InteractionAdminVO> getInteractionList(InteractionQueryRequest request);

    // ── 定时任务 ──
    /**
     * 定时同步计数到 DB
     */
    void syncInteractionCount();
}
