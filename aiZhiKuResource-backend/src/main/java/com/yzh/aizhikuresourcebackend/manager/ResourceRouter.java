package com.yzh.aizhikuresourcebackend.manager;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.ConcurrentHashSet;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.yzh.aizhikuresourcebackend.domain.entity.*;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.manager.upload.document.DocumentPreviewService;
import com.yzh.aizhikuresourcebackend.service.CategoryService;
import com.yzh.aizhikuresourcebackend.service.DocumentService;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.service.VideoService;
import com.yzh.aizhikuresourcebackend.service.review.AuditableResource;
import com.yzh.aizhikuresourcebackend.utils.JsonUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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

    /**
     * 资源信息缓存 TTL（分钟）
     */
    private static final long RESOURCE_INFO_CACHE_TTL_MINUTES = 10;

    /**
     * AI 系统用户 ID（seed_ai_system_user.sql，Layer 3 AI 以系统用户身份 approve/reject 同源）
     */
    private static final long AI_SYSTEM_USER_ID = 1L;
    @Resource
    private PictureService pictureService;
    @Resource
    private DocumentService documentService;
    @Resource
    private FileAccessService fileAccessService;
    @Resource
    @Lazy
    private VideoService videoService;
    @Resource
    private CategoryService categoryService;
    @Resource
    private CommonCacheManager commonCacheManager;
    @Resource
    private ResourceExistenceBloomFilter bloomFilter;

    /**
     * 获取资源基本信息（单个）
     * 先通过布隆过滤器拦截：绝对不存在的 ID 直接短路，不再打缓存/DB
     */
    public ResourceInfo getResourceInfo(String targetType, Long targetId) {
        // 前置布隆过滤器拦截：绝对不存在的 ID 直接短路，不再打缓存/DB
        if (bloomFilter.definitelyNotExists(targetType, targetId)) {
            return null;
        }
        String cacheKey = targetType + ":" + targetId;
        return commonCacheManager.get(
                CommonCacheManager.CACHE_RESOURCE_INFO,
                cacheKey,
                () -> loadFromDb(targetType, targetId),
                CommonCacheManager.CacheLevel.BOTH,
                RESOURCE_INFO_CACHE_TTL_MINUTES,
                ResourceInfo.class
        );
    }

    /**
     * 获取资源基本信息（单个）
     *
     * @param targetType 源类型
     * @param targetId   源ID
     * @return 源信息
     */
    public ResourceInfo loadFromDb(String targetType, Long targetId) {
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
    /*******************************************************************************************************************
     * 批量获取资源基本信息（带 Caffeine 本地缓存）
     *
     * 执行流程：
     *  1. 逐 key 查 CommonCacheManager(LOCAL) → 收集命中的
     *  2. 未命中的 bizId 走原 DB 批量 IN 查询（最多 1 次/类型）
     *  3. DB 结果逐条 put 回 CommonCacheManager
     *  4. 合并缓存命中 + DB 结果，返回完整 Map
     */
    public Map<Long, ResourceInfo> getResourceInfoBatch(String targetType, Set<Long> targetIds) {

        // 0. 校验
        if (CollUtil.isEmpty(targetIds)) return Collections.emptyMap();
        ResourceTypeEnum typeEnum = ResourceTypeEnum.getByValue(targetType);
        if (typeEnum == null) return Collections.emptyMap();

        // 1. 逐 key 查缓存，分离「命中」和「未命中」
        Map<Long, ResourceInfo> result = new ConcurrentHashMap<>();
        Set<Long> missedIds = new ConcurrentHashSet<>();

        for (Long bizId : targetIds) {
            String cacheKey = targetType + ":" + bizId;
            ResourceInfo cached = commonCacheManager.get(
                    CommonCacheManager.CACHE_RESOURCE_INFO,
                    cacheKey,
                    () -> null,                        // 仅查缓存，不触发 DB 加载
                    CommonCacheManager.CacheLevel.BOTH,
                    RESOURCE_INFO_CACHE_TTL_MINUTES,
                    ResourceInfo.class
            );
            if (cached != null) {
                result.put(bizId, cached);
            } else {
                missedIds.add(bizId);
            }
        }

        // 2. 未命中的走 DB 批量查询（复用原有 switch 分发）
        if (!missedIds.isEmpty()) {
            Map<Long, ResourceInfo> dbResult = switch (typeEnum) {
                case PICTURE -> batchGetPictureInfo(missedIds);
                case DOCUMENT -> batchGetDocumentInfo(missedIds);
                case VIDEO -> batchGetVideoInfo(missedIds);
                default -> Collections.emptyMap();
            };

            // 3. DB 结果写回缓存
            for (Map.Entry<Long, ResourceInfo> entry : dbResult.entrySet()) {
                result.put(entry.getKey(), entry.getValue());
                String cacheKey = targetType + ":" + entry.getKey();
                commonCacheManager.put(
                        CommonCacheManager.CACHE_RESOURCE_INFO,
                        cacheKey,
                        entry.getValue(),
                        CommonCacheManager.CacheLevel.LOCAL,
                        RESOURCE_INFO_CACHE_TTL_MINUTES
                );
            }
        }

        return result;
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
            case DOCUMENT -> searchDocumentIds(searchText);
            case VIDEO -> searchVideoIds(searchText);
        };
    }

    /**
     * 检查资源是否存在且有效
     */
    public boolean isResourceValid(String targetType, Long targetId) {
        ResourceInfo info = getResourceInfo(targetType, targetId);
        return info != null;
    }

    /**
     * 恢复违规资源（Layer 0 误判恢复）：reviewStatus REJECT → PASS，清空 AI 审核标记
     *
     * <p>⚠️ 2026-08-07 处置语义变更（与 rejectResource 配套）：资源不再软删，恢复 = 状态回置
     * （重新上架语义）。条件 UPDATE（仅 reviewStatus=REJECT 生效）防误操作把正常资源改坏。
     *
     * @param targetType 资源类型（picture / document / video）
     * @param targetId   资源 ID
     */
    public void restoreResource(String targetType, Long targetId) {
        ResourceTypeEnum type = ResourceTypeEnum.getByValue(targetType);
        if (type == null) {
            log.warn("恢复资源时类型无效: {}", targetType);
            return;
        }
        switch (type) {
            case PICTURE -> {
                LambdaUpdateWrapper<Picture> uw = new LambdaUpdateWrapper<>();
                uw.eq(Picture::getId, targetId)
                        .eq(Picture::getReviewStatus, ReviewStatusEnum.REJECT.getValue())  // 仅违规标记状态可恢复
                        .set(Picture::getReviewStatus, ReviewStatusEnum.PASS.getValue())
                        .set(Picture::getReviewMessage, null)
                        .set(Picture::getReviewerId, null)
                        .set(Picture::getReviewerName, null)
                        .set(Picture::getReviewTime, null);
                pictureService.update(null, uw);
            }
            case VIDEO -> {
                LambdaUpdateWrapper<Video> uw = new LambdaUpdateWrapper<>();
                uw.eq(Video::getId, targetId)
                        .eq(Video::getReviewStatus, ReviewStatusEnum.REJECT.getValue())
                        .set(Video::getReviewStatus, ReviewStatusEnum.PASS.getValue())
                        .set(Video::getReviewMessage, null)
                        .set(Video::getReviewerId, null)
                        .set(Video::getReviewTime, null);
                videoService.update(null, uw);
            }
            case DOCUMENT -> {
                LambdaUpdateWrapper<Document> uw = new LambdaUpdateWrapper<>();
                uw.eq(Document::getId, targetId)
                        .eq(Document::getReviewStatus, ReviewStatusEnum.REJECT.getValue())
                        .set(Document::getReviewStatus, ReviewStatusEnum.PASS.getValue())
                        .set(Document::getReviewMessage, null)
                        .set(Document::getReviewerId, null)
                        .set(Document::getReviewTime, null);
                documentService.update(null, uw);
            }
            default -> log.warn("暂不支持的类型: {}", targetType);
        }
    }

    /**
     * 违规资源标记"审核不通过"（Layer 0 命中 Block）：条件 UPDATE（仅 isDelete=0 生效）
     *
     * <p>⚠️ 2026-08-07 处置语义变更（用户决策）：**不再软删**——isDelete=1 会让管理端列表
     * （@TableLogic 自动过滤）与用户都看不到违规内容。改为仅置审核状态：
     * reviewStatus → REJECT(2)、reviewMessage = 违规原因（IMS 标签）、审核人 = AI 系统用户(1)、reviewTime。
     * 资源保留（管理端可见、空间属主可见含原因；公共图库非 PASS 不对外展示）。
     * 误判恢复：restoreResource 反向回置 PASS（重新上架语义）。
     *
     * @param targetType 资源类型（picture / document / video）
     * @param targetId   资源 ID
     * @param reason     违规原因（如"内容安全审核未通过（IMS: Sexy）"），写入 reviewMessage
     */
    public void rejectResource(String targetType, Long targetId, String reason) {
        ResourceTypeEnum type = ResourceTypeEnum.getByValue(targetType);
        if (type == null) return;
        String safeReason = StrUtil.sub(reason, 0, 200);   // 截断兜底（reviewMessage 列宽）
        Date now = new Date();
        switch (type) {
            case PICTURE -> {
                LambdaUpdateWrapper<Picture> uw = new LambdaUpdateWrapper<>();
                uw.eq(Picture::getId, targetId)
                        .eq(Picture::getIsDelete, 0)
                        .set(Picture::getReviewStatus, ReviewStatusEnum.REJECT.getValue())
                        .set(Picture::getReviewMessage, safeReason)
                        .set(Picture::getReviewerId, AI_SYSTEM_USER_ID)
                        .set(Picture::getReviewerName, "AI 内容安全")
                        .set(Picture::getReviewTime, now);
                pictureService.update(null, uw);
            }
            case VIDEO -> {
                LambdaUpdateWrapper<Video> uw = new LambdaUpdateWrapper<>();
                uw.eq(Video::getId, targetId)
                        .eq(Video::getIsDelete, 0)
                        .set(Video::getReviewStatus, ReviewStatusEnum.REJECT.getValue())
                        .set(Video::getReviewMessage, safeReason)
                        .set(Video::getReviewerId, AI_SYSTEM_USER_ID)
                        .set(Video::getReviewTime, now);
                videoService.update(null, uw);
            }
            case DOCUMENT -> {
                LambdaUpdateWrapper<Document> uw = new LambdaUpdateWrapper<>();
                uw.eq(Document::getId, targetId)
                        .eq(Document::getIsDelete, 0)
                        .set(Document::getReviewStatus, ReviewStatusEnum.REJECT.getValue())
                        .set(Document::getReviewMessage, safeReason)
                        .set(Document::getReviewerId, AI_SYSTEM_USER_ID)
                        .set(Document::getReviewTime, now);
                documentService.update(null, uw);
            }
            default -> { log.warn("暂不支持的类型: {}", targetType); }
        }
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
        // 缩略图通过 FileAccessService 统一路由（对齐 Document/Video 的处理方式）
        fillPictureThumbnail(info, picture.getThumbnailUrl(), picture.getReviewStatus(), picture.getVisibility());
        info.setAuthorId(picture.getUserId());
        info.setSpaceId(picture.getSpaceId());
        info.setCategoryName(getCategoryNameForAgent(picture.getCategoryId()));
        info.setTags(JsonUtils.parseArray(picture.getTags(), String.class));
        return info;
    }

    /**
     * 批量获取 PictureInfo
     */
    private Map<Long, ResourceInfo> batchGetPictureInfo(Set<Long> pictureIds) {
        List<Map<String, Object>> mapList = pictureService.getBaseMapper().selectMaps(new QueryWrapper<Picture>()
                .in("id", pictureIds)
                .select("id", "name", "introduction", "userId", "thumbnailUrl", "spaceId", "reviewStatus", "visibility"));

        return mapList.stream()
                .filter(map -> map.get("id") != null)
                .collect(Collectors.toMap(
                        map -> Long.parseLong(map.get("id").toString()),
                        this::mapToPictureResourceInfo));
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

    // ==================== Document 实现 ====================

    /**
     * 获取 DocumentInfo
     * 根据 documentId 查询 Document 表，返回 ResourceInfo
     *
     * @param documentId Document ID
     * @return ResourceInfo
     */
    private ResourceInfo getDocumentInfo(Long documentId) {
        Document document = documentService.getById(documentId);
        if (document == null) return null;
        return toDocumentResourceInfo(document);
    }

    /**
     * 批量获取 DocumentInfo（轻量：仅 select 必要列）
     */
    private Map<Long, ResourceInfo> batchGetDocumentInfo(Set<Long> documentIds) {
        List<Map<String, Object>> mapList = documentService.getBaseMapper().selectMaps(new QueryWrapper<Document>()
                .in("id", documentIds)
                .select("id", "title", "description", "userId", "thumbnailUrl", "spaceId", "reviewStatus", "visibility", "fileFormat"));

        return mapList.stream()
                .filter(map -> map.get("id") != null)
                .collect(Collectors.toMap(
                        map -> Long.parseLong(map.get("id").toString()),
                        this::mapToDocumentResourceInfo,
                        (a, b) -> a));
    }

    private ResourceInfo toDocumentResourceInfo(Document document) {
        ResourceInfo info = new ResourceInfo();
        info.setId(document.getId());
        info.setTitle(document.getTitle());
        info.setDescription(document.getDescription());
        info.setAuthorId(document.getUserId());
        info.setSpaceId(document.getSpaceId());
        info.setFileFormat(document.getFileFormat());
        fillDocumentThumbnail(info, document.getThumbnailUrl(), document.getReviewStatus(), document.getVisibility());
        info.setCategoryName(getCategoryNameForAgent(document.getCategoryId()));
        info.setTags(JsonUtils.parseArray((String) document.getTags(), String.class));
        return info;
    }

    /**
     * 文档缩略图：与 DocumentServiceImpl.buildVO 一致，生成可访问 URL
     */
    private void fillDocumentThumbnail(ResourceInfo info, String thumbnailUrl, Integer reviewStatus, String visibility) {
        if (StrUtil.isBlank(thumbnailUrl)) {
            return;
        }
        Document doc = new Document();
        doc.setReviewStatus(reviewStatus);
        doc.setVisibility(visibility);
        boolean isPublic = DocumentPreviewService.isDocumentPublic(doc);
        info.setThumbnail(fileAccessService.getAccessUrl(thumbnailUrl, isPublic));
    }

    private Integer toInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(value.toString());
    }

    /**
     * 图片缩略图：通过对齐 isPicturePublic 判断公开/私有，路由为可访问 URL
     * reviewStatus == PASS(1) && visibility == SHARED → 公开 → CDN
     * 其他情况 → 私有 → 预签名 URL
     */
    private void fillPictureThumbnail(ResourceInfo info, String thumbnailUrl, Integer reviewStatus, String visibility) {
        if (StrUtil.isBlank(thumbnailUrl)) {
            return;
        }
        boolean isPublic = reviewStatus != null && reviewStatus == 1
                && ResourceVisibilityEnum.SHARED.getValue().equals(visibility);
        info.setThumbnail(fileAccessService.getAccessUrl(thumbnailUrl, isPublic));
    }

    /**
     * 得到 Document ID 列表，供搜索使用
     */
    private List<Long> searchDocumentIds(String searchText) {
        LambdaQueryWrapper<Document> wrapper = new LambdaQueryWrapper<Document>()
                .and(w -> w.like(Document::getTitle, searchText)
                        .or()
                        .like(Document::getDescription, searchText))
                .select(Document::getId);

        List<Map<String, Object>> mapList = documentService.getBaseMapper().selectMaps(wrapper);

        return mapList.stream()
                .map(map -> Long.parseLong(map.get("id").toString()))
                .collect(Collectors.toList());
    }

    // ==================== Video 实现 ====================

    /**
     * 获取 VideoInfo
     * 根据 videoId 查询 Video 表，返回 ResourceInfo
     *
     * @param videoId 视频 ID
     * @return ResourceInfo，视频不存在时返回 null
     */
    private ResourceInfo getVideoInfo(Long videoId) {
        Video video = videoService.getById(videoId);
        if (video == null) return null;
        return toVideoResourceInfo(video);
    }

    /**
     * 批量获取 VideoInfo
     * 一次 listByIds 查询 Video 表，按 videoId 分组返回
     *
     * @param videoIds 视频 ID 集合
     * @return videoId → ResourceInfo 映射，无结果的 key 不在返回结果中
     */
    private Map<Long, ResourceInfo> batchGetVideoInfo(Set<Long> videoIds) {
        if (CollUtil.isEmpty(videoIds)) return Collections.emptyMap();
        List<Video> videos = videoService.listByIds(videoIds);
        return videos.stream()
                .collect(Collectors.toMap(Video::getId, this::toVideoResourceInfo, (a, b) -> a));
    }

    /**
     * 根据关键词搜索视频 ID 列表
     * 在 Video 表 title 字段中模糊匹配，最多返回 20 条
     *
     * @param searchText 搜索关键词（标题模糊匹配）
     * @return 匹配的视频 ID 列表，无结果时返回空列表
     */
    private List<Long> searchVideoIds(String searchText) {
        if (StrUtil.isBlank(searchText)) return Collections.emptyList();
        List<Video> videos = videoService.list(new LambdaQueryWrapper<Video>()
                .like(Video::getTitle, searchText)
                .select(Video::getId)
                .last("LIMIT 20"));
        return videos.stream().map(Video::getId).collect(Collectors.toList());
    }

    /**
     * 将 Video 实体映射为 ResourceInfo
     *
     * @param video Video 实体
     * @return 统一的资源信息结构（id / title / description / thumbnail / authorId / spaceId）
     */
    /**
     * 将 Video 实体映射为 ResourceInfo
     * 缩略图通过 FileAccessService 统一路由（对齐 VideoVO.buildVO 的处理方式）
     *
     * @param video Video 实体
     * @return 统一的资源信息结构
     */
    private ResourceInfo toVideoResourceInfo(Video video) {
        ResourceInfo info = new ResourceInfo();
        info.setId(video.getId());
        info.setTitle(video.getTitle());
        info.setDescription(video.getDescription());
        // 缩略图：通过 FileAccessService 生成完整可访问 URL（与 VideoVO.buildVO 一致）
        info.setThumbnail(fileAccessService.getAccessUrl(video.getThumbnailUrl(), true));
        info.setAuthorId(video.getUserId());
        info.setSpaceId(video.getSpaceId());
        info.setCategoryName(getCategoryNameForAgent(video.getCategoryId()));
        info.setTags(JsonUtils.parseArray((String) video.getTags(), String.class));
        return info;
    }

    /**
     * 将 Picture 表中的数据映射为 ResourceInfo
     * 缩略图通过 FileAccessService 统一路由（对齐 Document/Video 的处理方式）
     */
    private ResourceInfo mapToPictureResourceInfo(Map<String, Object> map) {
        ResourceInfo resourceInfo = new ResourceInfo();
        resourceInfo.setId(Long.parseLong(map.get("id").toString()));
        resourceInfo.setTitle(map.get("name") != null ? map.get("name").toString() : null);
        resourceInfo.setDescription(map.get("introduction") != null ? map.get("introduction").toString() : null);
        resourceInfo.setAuthorId(map.get("userId") != null ? Long.parseLong(map.get("userId").toString()) : null);
        resourceInfo.setSpaceId(map.get("spaceId") != null ? Long.parseLong(map.get("spaceId").toString()) : null);
        String thumbnailUrl = map.get("thumbnailUrl") != null ? map.get("thumbnailUrl").toString() : null;
        String visibility = map.get("visibility") != null ? map.get("visibility").toString() : null;
        fillPictureThumbnail(resourceInfo, thumbnailUrl, toInteger(map.get("reviewStatus")), visibility);
        return resourceInfo;
    }

    /**
     * 将 Document 表中的数据映射为 ResourceInfo
     */
    private ResourceInfo mapToDocumentResourceInfo(Map<String, Object> map) {
        ResourceInfo resourceInfo = new ResourceInfo();
        resourceInfo.setId(Long.parseLong(map.get("id").toString()));
        resourceInfo.setTitle(map.get("title") != null ? map.get("title").toString() : null);
        resourceInfo.setDescription(map.get("description") != null ? map.get("description").toString() : null);
        resourceInfo.setAuthorId(map.get("userId") != null ? Long.parseLong(map.get("userId").toString()) : null);
        resourceInfo.setSpaceId(map.get("spaceId") != null ? Long.parseLong(map.get("spaceId").toString()) : null);
        resourceInfo.setFileFormat(map.get("fileFormat") != null ? map.get("fileFormat").toString() : null);
        String thumbnailUrl = map.get("thumbnailUrl") != null ? map.get("thumbnailUrl").toString() : null;
        fillDocumentThumbnail(resourceInfo, thumbnailUrl, toInteger(map.get("reviewStatus")), map.get("visibility") != null ? map.get("visibility").toString() : null);
        return resourceInfo;
    }

    /**
     * 获取 AuditableResource 接口（返回 Picture/Document/Video，均已实现该接口）
     * 用于跨空间共享前置校验：拿到 reviewStatus 判断资源是否审核通过
     */
    public AuditableResource getAuditableResource(String targetType, Long targetId) {
        ResourceTypeEnum typeEnum = ResourceTypeEnum.getByValue(targetType);
        if (typeEnum == null) return null;
        return switch (typeEnum) {
            case PICTURE -> pictureService.getById(targetId);
            case DOCUMENT -> documentService.getById(targetId);
            case VIDEO -> videoService.getById(targetId);
        };
    }

    /**
     * 获取分类名称
     * 提供给 元信息 审查Agent 使用
     *
     * @param categoryId 分类 ID
     * @return 分类名称
     */
    private String getCategoryNameForAgent(Long categoryId) {
        if (categoryId == null) return null;
        Category category = categoryService.getById(categoryId);
        return category != null ? category.getName() : null;
    }
}