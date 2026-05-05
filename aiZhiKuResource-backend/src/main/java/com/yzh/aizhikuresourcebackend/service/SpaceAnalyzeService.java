package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.space.analyze.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.space.analyze.*;

import java.util.List;

/**
 * @author yzh
 *
 * @createDate 2026-04-22 16:55:02
 */
public interface SpaceAnalyzeService extends IService<Space> {

    /**
     * 获取空间使用大小分析
     *
     * @param spaceUsageAnalyzeRequest 空间使用大小分析请求
     * @param loginUser 登录用户
     * @return 空间使用大小分析结果
     */
    SpaceUsageAnalyzeResponse getAnalyzeSpaceUsage(SpaceUsageAnalyzeRequest spaceUsageAnalyzeRequest, User loginUser);

    /**
     * 获取空间分类分析
     *
     * @param spaceCategoryAnalyzeRequest 空间分类分析请求
     * @param loginUser 登录用户
     * @return 空间分类分析结果
     */
    List<SpaceCategoryAnalyzeResponse> getAnalyzeSpaceCategory(SpaceCategoryAnalyzeRequest spaceCategoryAnalyzeRequest, User loginUser);

    /**
     * 获取空间标签分析
     *
     * @param spaceTagAnalyzeRequest 空间标签分析请求
     * @param loginUser 登录用户
     * @return 空间标签分析结果
     */
    List<SpaceTagAnalyzeResponse> getAnalyzeSpaceTag(SpaceTagAnalyzeRequest spaceTagAnalyzeRequest, User loginUser);

    /**
     * 获取空间大小分析
     *
     * @param spaceSizeAnalyzeRequest 空间大小分析请求
     * @param loginUser 登录用户
     * @return 空间大小分析结果
     */
    List<SpaceSizeAnalyzeResponse> getAnalyzeSpaceSize(SpaceSizeAnalyzeRequest spaceSizeAnalyzeRequest, User loginUser);

    /**
     * 获取用户上传行为分析请求
     *
     * @param spaceUserAnalyzeRequest 空间用户上传行为分析请求
     * @param loginUser 登录用户
     * @return 空间用户上传行为分析请求结果
     */
    List<SpaceUserAnalyzeResponse> getAnalyzeSpaceUser(SpaceUserAnalyzeRequest spaceUserAnalyzeRequest, User loginUser);

    /**
     * 获取空间排行分析请求
     *
     * @param spaceRankAnalyzeRequest 空间排行分析请求
     * @param loginUser 登录用户
     * @return 空间排行分析请求结果
     */
    List<Space> getSpaceRankAnalyze(SpaceRankAnalyzeRequest spaceRankAnalyzeRequest, User loginUser);
}
