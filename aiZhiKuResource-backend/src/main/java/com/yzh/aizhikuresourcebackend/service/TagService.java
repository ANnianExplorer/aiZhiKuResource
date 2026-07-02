package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Tag;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagAdminVO;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagCloudVO;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagVO;

import java.util.List;

/**
 * @author yzh
 * @description 针对表【tag(标签表)】的数据库操作Service
 * @createDate 2026-06-30 17:36:07
 */
public interface TagService extends IService<Tag> {
    /**
     * 标签列表（分页，支持搜索）
     *
     * @param request 标签查询请求
     * @return 分页标签列表
     */
    Page<TagAdminVO> listTags(TagQueryRequest request);

    /**
     * 标签列表（VO）
     *
     * @param targetType 目标类型（资源类型）
     * @return 标签列表
     */
    List<TagVO> listActiveTagsForUser(String targetType);

    /**
     * 热门标签 -- 用户
     * @param request 热门标签请求
     * @return 热门标签列表
     */
    List<TagVO> getHotTagsVO(TagHotCloudRequest request);

    /**
     * 热门标签 -- 管理
     *
     * @param targetType 目标类型（资源类型）
     * @param limit      热门标签数量限制
     * @param noCache    是否使用缓存
     * @return 热门标签列表
     */
    List<Tag> getHotTags(String targetType, int limit, boolean noCache);
    /**
     * 标签联想（前缀搜索）
     *
     * @param request 标签联想请求
     * @return 联想标签列表
     */
    List<TagVO> suggestTags(TagSuggestRequest request);

    /**
     * 标签云数据
     * @param request 标签云请求
     * @return 标签云数据列表
     */
    List<TagCloudVO> getTagCloud(TagHotCloudRequest request);

    /**
     * 相关标签（基于共现）
     *
     * @param request 标签相关请求
     * @return 相关标签列表
     */
    List<TagVO> getRelatedTags(TagRelatedRequest request);

    /**
     * 新增标签（管理员）
     *
     * @param request   标签新增请求
     * @param creatorId 创建者ID
     * @return 新增的标签
     */
    Tag addTag(TagAddRequest request, Long creatorId);

    /**
     * 编辑标签（管理员）
     *
     * @param request 标签更新请求
     * @param userId  用户ID
     */
    void updateTag(TagUpdateRequest request, Long userId);

    /**
     * 删除标签（管理员，物理删除关联）
     *
     * @param request 删除标签请求
     */
    void deleteTag(TagDeleteRequest request);

    /**
     * 获取标签查询条件
     *
     * @param request 标签查询请求
     * @return 标签查询条件
     */
    QueryWrapper<Tag> getQueryWrapper(TagQueryRequest request);

    /**
     * 同步标签资源数量
     */
    void syncTagResourceCount();

    /**
     * 重建所有标签资源集合
     */
    void rebuildAllTagResourceSets();

    /**
     * 启停用标签
     *
     * @param request 启停用标签请求
     */
    void updateStatus(TagStatusRequest request);
}
