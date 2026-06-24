package com.yzh.aizhikuresourcebackend.manager;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 资源路由器 — 根据 targetType 分发到对应资源服务
 * 设计思路：
 * 1. 定义统一的资源信息结构 ResourceInfo（id, title, thumbnail, authorId）
 * 2. 每种资源类型实现各自的查询逻辑
 * 3. 调用方只需传 targetType + targetId，不关心底层是哪张表
 * <p>
 * 使用场景：
 * - 我的点赞历史 → 根据 targetType 填充 targetTitle/targetThumbnail
 * - 我的收藏列表 → 同上
 * - 热门资源排行 → 根据 targetType 查资源基本信息
 * - 搜索我的点赞 → 根据 targetType 在对应资源表模糊搜索
 * </p>
 *
 * @author yzh
 * @since 2026/6/23
 */
@Component
@Slf4j
public class ResourceRouter {

    @Resource
    private PictureService pictureService;

    // todo 后续接入 documentService、videoService

    /**
     * 获取资源基本信息（单个）
     *
     * @param targetType 资源类型：picture/document/video
     * @param targetId   资源ID
     * @return 资源基本信息（title, thumbnail, authorId），不存在返回 null
     */
    public ResourceInfo getResourceInfo(String targetType, Long targetId) {
        ResourceTypeEnum typeEnum = ResourceTypeEnum.getByValue(targetType);
        if (typeEnum == null) {
            log.warn("未知的资源类型: {}", targetType);
            return null;
        }
        return switch (typeEnum) {
            case PICTURE -> getPictureInfo(targetId);
            case DOCUMENT -> getDocumentInfo(targetId);
            case VIDEO -> getVideoInfo(targetId);
        };
    }

    /**
     * 批量获取资源基本信息
     *
     * @param targetType 资源类型
     * @param targetIds  资源 ID集合
     * @return targetId → ResourceInfo 映射
     */
    public Map<Long, ResourceInfo> getResourceInfoBatch(String targetType, Set<Long> targetIds) {
        if (CollUtil.isEmpty(targetIds)) return Collections.emptyMap();
        ResourceTypeEnum typeEnum = ResourceTypeEnum.getByValue(targetType);
        if (typeEnum == null) return Collections.emptyMap();
        return switch (typeEnum) {
            case PICTURE -> batchGetPictureInfo(targetIds);
            case DOCUMENT -> Collections.emptyMap();  // todo
            case VIDEO -> Collections.emptyMap();      // todo
        };
    }

    /**
     * 根据关键词搜索资源ID列表
     * 用于：在我的点赞/收藏中搜索（需要先在资源表中搜，再去互动表关联）
     *
     * @param targetType 资源类型
     * @param searchText 搜索关键词
     * @return 匹配的资源ID列表
     */
    public List<Long> searchResourceIds(String targetType, String searchText) {
        if (StrUtil.isBlank(searchText)) return Collections.emptyList();
        ResourceTypeEnum typeEnum = ResourceTypeEnum.getByValue(targetType);
        if (typeEnum == null) return Collections.emptyList();
        return switch (typeEnum) {
            case PICTURE -> searchPictureIds(searchText);
            case DOCUMENT -> Collections.emptyList();  // todo
            case VIDEO -> Collections.emptyList();      // todo
        };
    }

    /**
     * 检查资源是否存在且有效
     */
    public boolean isResourceValid(String targetType, Long targetId) {
        ResourceInfo info = getResourceInfo(targetType, targetId);
        return info != null;
    }

    // ==================== Picture 实现 ====================

    /**
     * 获取 PictureInfo
     * 根据 pictureId 查询 Picture 表，返回 ResourceInfo
     *
     * @param pictureId Picture ID
     * @return ResourceInfo
     */
    private ResourceInfo getPictureInfo(Long pictureId) {
        Picture picture = pictureService.getById(pictureId);
        if (picture == null) return null;
        ResourceInfo info = new ResourceInfo();
        info.setId(picture.getId());
        info.setTitle(picture.getName());
        info.setDescription(picture.getIntroduction());
        info.setThumbnail(picture.getThumbnailUrl());
        info.setAuthorId(picture.getUserId());
        return info;
    }

    /**
     * 批量获取 PictureInfo
     */
    private Map<Long, ResourceInfo> batchGetPictureInfo(Set<Long> pictureIds) {
        // 只查需要的 4 个字段，不加载tags/color/spaceId 等无用字段
        List<Map<String, Object>> mapList = pictureService.getBaseMapper().selectMaps(new QueryWrapper<Picture>()
                .in("id", pictureIds)
                .select("id", "name","introduction",
                        "userId",
                        "thumbnailUrl"));

        return mapList.stream()
                .filter(map -> map.get("id") != null)
                .collect(Collectors.toMap(
                        map -> Long.parseLong(map.get("id").toString()),
                        map -> {
                            ResourceInfo resourceInfo = new ResourceInfo();
                            resourceInfo.setId(Long.parseLong(map.get("id").toString()));
                            resourceInfo.setTitle(map.get("name") != null ? map.get("name").toString() : null);
                            resourceInfo.setDescription(map.get("introduction") != null ? map.get("introduction").toString() : null);
                            resourceInfo.setAuthorId(map.get("userId") != null ? Long.parseLong(map.get("userId").toString()) : null);
                            resourceInfo.setThumbnail(map.get("thumbnailUrl") != null ? map.get("thumbnailUrl").toString() : null);
                            return resourceInfo;
                        }));
    }

    /**
     * 得到 Picture ID 列表，供搜索使用
     * 搜索条件：name 或 introduction 包含 searchText，且未删除
     * 注意：这里只返回 ID 列表，后续再批量查询详情，避免一次查询返回过多数据
     *
     * @param searchText 搜索关键词
     * @return 匹配的 Picture ID 列
     */
    private List<Long> searchPictureIds(String searchText) {
        LambdaQueryWrapper<Picture> wrapper = new LambdaQueryWrapper<Picture>()
                .and(w -> w.like(Picture::getName, searchText)
                        .or()
                        .like(Picture::getIntroduction, searchText))
                .select(Picture::getId);

        // mapList 的格式示例是：{"id": 1}
        List<Map<String, Object>> mapList = pictureService.getBaseMapper().selectMaps(wrapper);

        return mapList.stream()
                .map(
                        map -> Long.parseLong(map.get("id").toString()))
                .collect(Collectors.toList());
    }

    // ==================== Document / Video 占位 ====================

    private ResourceInfo getDocumentInfo(Long documentId) {
        // todo 文档资源接入时实现
        return null;
    }

    private ResourceInfo getVideoInfo(Long videoId) {
        // todo 视频资源接入时实现
        return null;
    }
}