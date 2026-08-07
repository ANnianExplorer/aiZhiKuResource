package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.*;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceTag;
import com.yzh.aizhikuresourcebackend.domain.entity.Tag;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.ResourceTagVO;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagAdminVO;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagCloudVO;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager.CacheLevel;
import com.yzh.aizhikuresourcebackend.mapper.TagMapper;
import com.yzh.aizhikuresourcebackend.service.ResourceTagService;
import com.yzh.aizhikuresourcebackend.service.TagService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【tag(标签表)】的数据库操作Service实现
 * @createDate 2026-06-30 17:36:07
 */
@Service
@Slf4j
public class TagServiceImpl extends ServiceImpl<TagMapper, Tag> implements TagService {

    private static final int TAG_CLOUD_WEIGHT_SCALE = 10; // 标签云权重缩放
    @Resource
    private UserService userService;
    @Resource
    @Lazy
    private ResourceTagService resourceTagService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    // 注入门面（替换直接注入的 StringRedisTemplate，或并存渐进迁移）
    @Resource
    private CommonCacheManager commonCacheManager;

    /**
     * 添加标签
     * 名称归一化：trim + 唯一约束
     *
     * @param request   添加标签请求
     * @param creatorId 创建者id
     * @return 标签
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Tag addTag(TagAddRequest request, Long creatorId) {
        // 1. 参数校验
        // 判重
        String name = request.getName().trim();
        if (checkTagExist(name)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "标签已存在");
        }
        // 2. 插入标签
        Tag tag = new Tag();
        tag.setName(name);
        tag.setIcon(request.getIcon());
        tag.setColor(request.getColor());
        tag.setDescription(request.getDescription());
        tag.setSource(request.getSource() != null ? request.getSource() : "system");
        tag.setCreatorId(creatorId);
        tag.setIsOfficial(request.getIsOfficial() == null ? 1 : request.getIsOfficial()); // 默认为官方标签
        tag.setStatus(1);
        tag.setResourceCount(0);
        boolean save = this.save(tag);
        ThrowUtils.throwIf(!save, ErrorCode.SYSTEM_ERROR, "标签添加失败");

        invalidateTagCaches();   // 失效缓存
        return tag;
    }

    /**
     * 修改标签
     *
     * @param request 修改标签请求
     * @param userId  用户id
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateTag(TagUpdateRequest request, Long userId) {
        // 1. 参数校验
        Long id = request.getId();
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "标签ID不合法");
        Tag tag = this.getById(id);
        ThrowUtils.throwIf(tag == null, ErrorCode.NOT_FOUND_ERROR, "标签不存在");
        // 只有管理员且标签创建者可以修改标签
        // controller 层已经做 @ActhCheck 注解拦截非管理员用户，所以这里只需要判断是否是创建者即可
        // todo 暂时系统只有一个管理员，后续可以考虑多管理员的情况
        if (!Objects.equals(tag.getCreatorId(), userId)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权限修改标签");
        }
        // 2. 修改标签
        // 先保留旧名称
        String newName = request.getName() != null ? request.getName().trim() : null;

        // 3. 判断标签名称是否重复
        if (newName != null && !newName.equals(tag.getName())) {
            ThrowUtils.throwIf(checkTagExist(newName), ErrorCode.PARAMS_ERROR, "标签已存在");
        }

        // 4. 修改标签
        BeanUtils.copyProperties(request, tag);
        tag.setEditTime(new Date());

        boolean update = this.updateById(tag);
        ThrowUtils.throwIf(!update, ErrorCode.SYSTEM_ERROR, "标签修改失败");
        invalidateTagCaches();   // 失效缓存
    }

    /**
     * 删除标签
     *
     * @param request 删除标签请求
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTag(TagDeleteRequest request) {
        Long id = request.getId();
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "标签ID不合法");
        Tag tag = this.getById(id);
        ThrowUtils.throwIf(tag == null, ErrorCode.NOT_FOUND_ERROR, "标签不存在");

        // 先查好需要清理的 Redis key，再删
        List<String> targetTypes = resourceTagService.list(
                        new LambdaQueryWrapper<ResourceTag>()
                                .eq(ResourceTag::getTagId, id)
                )
                .stream()
                .map(ResourceTag::getTargetType)
                .distinct() // 去重，避免重复删除同一个 key
                .toList();
        try {
            boolean remove = this.removeById(id);
            ThrowUtils.throwIf(!remove, ErrorCode.SYSTEM_ERROR, "标签删除失败");
            resourceTagService.remove(new LambdaQueryWrapper<ResourceTag>()
                    .eq(ResourceTag::getTagId, id));  // ← 补回来 删除逻辑
        } catch (Exception e) {
            log.error("删除标签失败: id={}, name={}", id, tag.getName(), e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "标签删除失败");
        }


        // deleteTag 里目前只调用了 invalidateTagCaches()，遗漏了 Set 清除
        // 应该补上：
        targetTypes.forEach(type -> stringRedisTemplate.delete(
                "aiZhiKu:tag:resources:" + id + ":" + type));
        log.info("删除标签: id={}, name={}", id, tag.getName());

        invalidateTagCaches();   // 失效缓存
    }

    /**
     * 标签列表（分页，支持搜索） -- 管理员
     *
     * @param request 搜索条件
     * @return 标签列表
     */
    @Override
    public Page<TagAdminVO> listTags(TagQueryRequest request) {
        // todo 可以考虑缓存，因为标签数据不会频繁变动，且标签数量不会很多
        QueryWrapper<Tag> queryWrapper = getQueryWrapper(request);

        Page<Tag> page = this.page(new Page<>(request.getCurrent(), request.getPageSize()), queryWrapper);

        // 获取标签列表
        List<Tag> tagList = page.getRecords();
        if (tagList.isEmpty()) {
            return new Page<>(request.getCurrent(), request.getPageSize(), 0);
        }
        // 查询创建者信息
        Set<Long> creatorIds = tagList.stream().map(Tag::getCreatorId).collect(Collectors.toSet());
        Map<Long, UserVO> creatorMap = userService.listByIds(creatorIds).stream().map(
                user -> {
                    return userService.getUserVO(user);
                }
        ).collect(Collectors.toMap(UserVO::getId, userVO -> userVO));
        // 查询资源关联信息
        Set<Long> tagIds = tagList.stream().map(Tag::getId).collect(Collectors.toSet());
        // 查询每个标签关联的资源（不聚合，直接查关联记录）
        LambdaQueryWrapper<ResourceTag> rtQuery = new LambdaQueryWrapper<>();
        rtQuery.select(ResourceTag::getTagId, ResourceTag::getTargetId, ResourceTag::getTargetType)
                .in(ResourceTag::getTagId, tagIds);
        List<ResourceTag> rtList = resourceTagService.list(rtQuery);
        Map<Long, List<ResourceTagVO>> resourceTagMap = new HashMap<>();
        for (ResourceTag rt : rtList) {
            ResourceTagVO resourceTagVO = new ResourceTagVO();
            resourceTagVO.setTagId(rt.getTagId());
            resourceTagVO.setTargetType(rt.getTargetType());
            resourceTagVO.setTargetId(rt.getTargetId());
            resourceTagMap.computeIfAbsent(rt.getTagId(), k -> new ArrayList<>()).add(resourceTagVO);
        }

        Page<TagAdminVO> tagAdminVOPage = new Page<>(request.getCurrent(), request.getPageSize(), page.getTotal());
        tagAdminVOPage.setRecords(
                tagList.stream().map(tag -> {
                    TagAdminVO tagAdminVO = new TagAdminVO();
                    BeanUtils.copyProperties(tag, tagAdminVO);
                    if (creatorMap.containsKey(tag.getCreatorId())) {
                        tagAdminVO.setCreator(creatorMap.get(tag.getCreatorId()));
                    }
                    tagAdminVO.setResourceTag(resourceTagMap.getOrDefault(tag.getId(), Collections.emptyList()));
                    return tagAdminVO;
                }).toList()
        );

        return tagAdminVOPage;
    }

    /**
     * 标签列表（分页，支持搜索） -- 用户
     *
     * @param targetType 资源类型
     * @return 标签列表
     */
    @Override
    public List<TagVO> listActiveTagsForUser(String targetType) {
        String cacheKey = "user:active:" + (targetType == null ? "all" : targetType);
        return commonCacheManager.getList(
                CommonCacheManager.CACHE_TAG_LIST,
                cacheKey,
                () -> {
                    LambdaQueryWrapper<Tag> wrapper = new LambdaQueryWrapper<Tag>()
                            .eq(Tag::getStatus, 1)
                            .orderByDesc(Tag::getIsOfficial)
                            .orderByDesc(Tag::getResourceCount)
                            .last("LIMIT 200"); // 防御性上限
                    if (StringUtils.isNotBlank(targetType)) {
                        // ⚠️ resource_tag 列名为驼峰（tagId/targetType，map-underscore-to-camel-case=false），裸 SQL 不能写下划线
                        wrapper.apply(
                                "id IN (SELECT DISTINCT tagId FROM resource_tag WHERE targetType = {0})",
                                targetType);
                    }
                    return this.list(wrapper).stream().map(TagVO::tagToVO).toList();
                },
                CacheLevel.BOTH,
                24 * 60 * 60, // 缓存 24 小时（单位：分钟）
                TagVO.class
        );
    }

    /**
     * 获取最热门的标签 -- 管理员
     *
     * @param targetType 目标类型
     * @param limit      数量限制
     * @return 最热门的标签
     */
    @Override
    public List<Tag> getHotTags(String targetType, int limit, boolean noCache) {

        String cacheKey = "admin" + (targetType != null ? targetType : "all") + ":" + limit;

        // 强制刷新时先清缓存
        if (noCache) {
            commonCacheManager.invalidateAll(CommonCacheManager.CACHE_TAG_HOT, CacheLevel.BOTH);
        }
        /**
         * SELECT * FROM tag
         * WHERE status = 1
         * AND id IN (SELECT DISTINCT tagId FROM resource_tag WHERE targetType = 'picture')
         * ORDER BY resourceCount DESC
         * LIMIT 50
         */
        return commonCacheManager.getList(
                CommonCacheManager.CACHE_TAG_HOT,
                cacheKey,
                () -> {
                    // loader：DB 查询热门标签
                    LambdaQueryWrapper<Tag> wrapper = new LambdaQueryWrapper<Tag>()
                            .eq(Tag::getStatus, 1)
                            .orderByDesc(Tag::getResourceCount)
                            .last("LIMIT " + limit);
                    if (targetType != null) {
                        // ⚠️ resource_tag 列名为驼峰（tagId/targetType，map-underscore-to-camel-case=false），裸 SQL 不能写下划线
                        wrapper.apply(
                                "id IN (SELECT DISTINCT tagId FROM resource_tag WHERE targetType = {0})", // DISTINCT：去重
                                targetType
                        );
                    }
                    return this.list(wrapper);
                },
                CacheLevel.BOTH,
                30,
                Tag.class
        );
    }

    /**
     * 获取最热门的标签 -- 用户
     *
     * @param request 请求参数
     * @return 最热门的标签
     */
    @Override
    public List<TagVO> getHotTagsVO(TagHotCloudRequest request) {
        int limit = request.getLimit() != null ? Math.min(request.getLimit(), 100) : 50;
//        String targetType = request.getTargetType();
//        // key：targetType + limit 组合，不同参数各自缓存
        // 用户就直接看全部的得了
        String cacheKey = "all:" + limit;

        // 接入底座门面缓存
        return commonCacheManager.getList(
                CommonCacheManager.CACHE_TAG_HOT,
                cacheKey,
                () -> {
                    // loader：DB 查询热门标签
                    LambdaQueryWrapper<Tag> wrapper = new LambdaQueryWrapper<Tag>()
                            .eq(Tag::getStatus, 1)
                            .orderByDesc(Tag::getResourceCount)
                            .last("LIMIT " + limit);
                    return this.list(wrapper).stream()
                            .map(TagVO::tagToVO)
                            .toList();
                },
                CacheLevel.BOTH,
                30, // 缓存 30 分钟
                TagVO.class
        );
    }

    /**
     * 搜索标签（输入联想）
     * 用户输入前缀，返回匹配的标签列表
     *
     * @param request 搜索请求
     * @return 匹配的标签列表
     */
    @Override
    public List<TagVO> suggestTags(TagSuggestRequest request) {
        String prefix = request.getPrefix();
        int limit = request.getLimit() != null ? Math.min(request.getLimit(), 50) : 10;
        // 输入为空，返回空列表
        if (prefix == null || prefix.isBlank()) return Collections.emptyList();
        // 归一化：去前后空格 + 小写
        String cacheKey = prefix.trim().toLowerCase() + ":" + limit;

        // 接入底座门面缓存
        return commonCacheManager.get(
                CommonCacheManager.CACHE_TAG_SUGGEST,
                cacheKey,
                () -> {
                    // 构建查询
                    List<Tag> tagList = this.list(new LambdaQueryWrapper<Tag>()
                            .likeRight(Tag::getName, prefix.trim())
                            .eq(Tag::getStatus, 1)
                            .orderByDesc(Tag::getResourceCount)
                            .last("LIMIT " + limit));
                    return tagList.stream().map(TagVO::tagToVO).toList();
                },
                CacheLevel.LOCAL,   // 联想词仅本地缓存
                3
        );
    }

    /**
     * 标签云数据 -- 管理员
     * 返回标签列表 + 权重（用于前端标签云展示）
     *
     * @param request 请求参数
     * @return 标签云数据列表
     */
    @Override
    public List<TagCloudVO> getTagCloud(TagHotCloudRequest request) {
        int limit = request.getLimit() != null ? Math.min(request.getLimit(), 100) : 50;
        String targetType = request.getTargetType();
        String cacheKey = "admin" + (targetType != null ? targetType : "all") + ":" + limit;
        return commonCacheManager.getList(
                CommonCacheManager.CACHE_TAG_CLOUD,
                cacheKey,
                () -> {
                    LambdaQueryWrapper<Tag> wrapper = new LambdaQueryWrapper<Tag>()
                            .eq(Tag::getStatus, 1)
                            .gt(Tag::getResourceCount, 0)
                            .orderByDesc(Tag::getResourceCount)
                            .last("LIMIT " + limit);
                    if (targetType != null) {
                        // ⚠️ resource_tag 列名为驼峰（tagId/targetType，map-underscore-to-camel-case=false），裸 SQL 不能写下划线
                        wrapper.apply(
                                "id IN (SELECT DISTINCT tagId FROM resource_tag WHERE targetType = {0})", // DISTINCT：去重
                                targetType
                        );
                    }
                    List<Tag> tags = this.list(wrapper);
                    if (tags.isEmpty()) return Collections.emptyList();
                    // 归一化权重，最大 TAG_CLOUD_WEIGHT_SCALE
                    int maxCount = tags.get(0).getResourceCount();
                    return tags.stream().map(tag -> {
                        double weight = maxCount > 0
                                ? (tag.getResourceCount() * TAG_CLOUD_WEIGHT_SCALE * 1.0 / maxCount) // 归一化
                                : 1.0;
                        TagCloudVO vo = new TagCloudVO();
                        vo.setId(tag.getId());
                        vo.setName(tag.getName());
                        vo.setColor(tag.getColor());
                        vo.setCount(tag.getResourceCount());
                        vo.setWeight((int) Math.ceil(weight));
                        return vo;
                    }).toList();
                },
                CacheLevel.BOTH,
                30, // 缓存 30 分钟
                TagCloudVO.class
        );
    }

    /**
     * 获取相关标签 -- 用户端
     * <p>
     * 使用的是 标签 共现矩阵 来完成
     *
     * @param request 请求参数
     * @return 相关标签列表
     */
    @Override
    public List<TagVO> getRelatedTags(TagRelatedRequest request) {
        Long tagId = request.getTagId();
        if (tagId == null) return Collections.emptyList();
        int limit = request.getLimit() != null ? Math.min(request.getLimit(), 20) : 10;

        String cacheKey = tagId + ":" + limit;

        return commonCacheManager.get(
                CommonCacheManager.CACHE_TAG_RELATED,
                cacheKey,
                () -> fetchRelatedTagsFromRedis(tagId, limit),  // 内部走 ZSet ZREVRANGE
                CacheLevel.LOCAL,   // 共现关系较稳定，本地缓存够用
                5
        );
    }

    /**
     * 从 Redis ZSet 读取相关标签（Fix-7 读端）
     * <p>
     * key：aiZhiKu:tag:related:{tagId}
     * member：共现的 tagId（字符串）
     * score：共现次数（用于排序）
     * <p>
     * 使用 ZREVRANGE，O(log N + limit)，比 KEYS 扫描快几个量级。
     *
     * @param tagId 目标标签 ID
     * @param limit 返回数量上限
     * @return 按共现次数倒序的相关标签 VO 列表；ZSet 不存在或为空时返回空列表
     */
    private List<TagVO> fetchRelatedTagsFromRedis(Long tagId, int limit) {
        String key = "aiZhiKu:" + CommonCacheManager.CACHE_TAG_RELATED + ":" + tagId;
        // ZREVRANGE：按 score 从大到小取 Top N，O(log N + limit)
        Set<String> members = stringRedisTemplate.opsForZSet()
                .reverseRange(key, 0, (long) limit - 1);
        if (members == null || members.isEmpty()) return Collections.emptyList();

        List<Long> relatedIds = members.stream()
                .map(Long::parseLong)
                .collect(Collectors.toList());
        // 批量查库，过滤掉已被停用的标签
        return this.list(new LambdaQueryWrapper<Tag>()
                        .in(Tag::getId, relatedIds)
                        .eq(Tag::getStatus, 1))
                .stream()
                .map(TagVO::tagToVO)
                .toList();
    }

    /**
     * 获取查询条件
     *
     * @param request 查询条件
     * @return 查询条件
     */
    @Override
    public QueryWrapper<Tag> getQueryWrapper(TagQueryRequest request) {
        QueryWrapper<Tag> queryWrapper = new QueryWrapper<>();
        if (request == null) return queryWrapper;

        Long id = request.getId();
        String name = request.getName();
        String color = request.getColor();
        String description = request.getDescription();
        String source = request.getSource();
        Long creatorId = request.getCreatorId();
        Integer status = request.getStatus();
        Integer isOfficial = request.getIsOfficial();
        String searchText = request.getSearchText();
        Date startTime = request.getStartTime();
        Date endTime = request.getEndTime();
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();


        // 添加查询条件
        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(StrUtil.isNotBlank(name), "name", name);
        queryWrapper.eq(StrUtil.isNotBlank(color), "color", color);
        queryWrapper.like(StrUtil.isNotBlank(description), "description", description);
        queryWrapper.eq(StrUtil.isNotBlank(source), "source", source);
        queryWrapper.eq(ObjectUtil.isNotEmpty(creatorId), "creatorId", creatorId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(status), "status", status);
        queryWrapper.eq(ObjectUtil.isNotEmpty(isOfficial), "isOfficial", isOfficial);

        // 时间范围
        queryWrapper.ge(ObjUtil.isNotEmpty(startTime), "updateTime", startTime);
        queryWrapper.lt(ObjUtil.isNotEmpty(endTime), "updateTime", endTime);

        // searchText，模糊搜索，同时支持name、description
        if (StrUtil.isNotBlank(searchText)) {
            queryWrapper.and(
                    wrapper -> wrapper.like("name", searchText)
                            .or()
                            .like("description", searchText)
            );
        }

        // 动态排序（借鉴 Category 的排序模式）
        if (StrUtil.isNotBlank(sortField)) {
            ThrowUtils.throwIf(
                    !SortFieldsConstant.TAG_AND_CATEGORY_ALLOWED_SORT_FIELDS.contains(sortField),
                    ErrorCode.PARAMS_ERROR, "非法排序字段"
            );
            queryWrapper.orderBy(StrUtil.isNotBlank(sortField), "ascend".equals(sortOrder), sortField);
        }
        return queryWrapper;
    }

    /**
     * 同步 Redis Set（tag:resources:{tagId}）
     * 从 DB 全量重建，供快速交集/并集查询
     * <p>
     * // 缓存存的是 targetId 的集合，但是不同资源的 targetId 可能会重复，key 需要加上 targetType
     * 例如：
     * tagId=1, targetType=article, targetId=1001
     * tagId=1, targetType=video, targetId=1001
     * 这两个 targetId 是不同的资源，所以在 Redis Set 中需要区分
     * 可以使用 "targetType:targetId" 作为 Redis Set 的成员，例如：
     * SADD aiZhiKu:tag:resources:1 article:1001
     * SADD aiZhiKu:tag:resources:1 video:1001
     * 这样在做交集/并集时就不会混淆不同资源
     */
    public void rebuildTagResourceSet(Long tagId, String targetType) {
        String key = "aiZhiKu:tag:resources:" + tagId + ":" + targetType;
        stringRedisTemplate.delete(key);
        List<ResourceTag> rts = resourceTagService.list(
                new LambdaQueryWrapper<ResourceTag>()
                        .eq(ResourceTag::getTagId, tagId)
                        .eq(ResourceTag::getTargetType, targetType));  // 加上 targetType 过滤
        if (!rts.isEmpty()) {
            String[] values = rts.stream()
                    .map(rt -> String.valueOf(rt.getTargetId()))
                    .toArray(String[]::new);
            stringRedisTemplate.opsForSet().add(key, values);
            stringRedisTemplate.expire(key, Duration.ofHours(24));
        }
    }

    /**
     * 定时重建 Redis Set（aiZhiKu:tag:resources:{tagId}）
     * 每小时执行，供快速集合运算
     */
    @Override
    @Scheduled(fixedRate = 3600000) // 每小时执行一次
    @DistributedScheduledLock(key = "tag:rebuildAllSets", leaseSeconds = 600) // 分布式锁，避免多实例同时执行
    public void rebuildAllTagResourceSets() {
        List<Tag> tags = this.list(new LambdaQueryWrapper<Tag>()
                .eq(Tag::getStatus, 1));
        // 批量得到 tagId
        List<Long> tagIds = tags.stream().map(Tag::getId).toList();
        List<ResourceTag> resourceTags = resourceTagService.list(new LambdaQueryWrapper<ResourceTag>()
                .in(ResourceTag::getTagId, tagIds));

        resourceTags.forEach(
                resourceTag -> {
                    rebuildTagResourceSet(resourceTag.getTagId(), resourceTag.getTargetType());
                }
        );

        log.info("重建标签 Redis Set: {} 个标签", tags.size());
    }


    // ==================== 定时任务 ====================

    /**
     * 定时同步标签关联资源数（Redis delta → DB）
     * 每 24 小时执行，CASE WHEN 批量更新，避免 N 次 UPDATE
     * <p>
     * 用 commonCacheManager.drainCounters() 替换原来的 KEYS + multiGet + delete：
     * - SCAN 非阻塞（原 KEYS 是 O(N) 阻塞）
     * - Lua 脚本原子读取并清空（消除 MGET 和 DEL 之间的竞态窗口）
     */
    @Override
    @Scheduled(fixedRate = 86400000) // 见 §2.5 修复配置键冲突
    @DistributedScheduledLock(key = "tag:syncResourceCount", leaseSeconds = 300)
    public void syncTagResourceCount() {
        // Step 1：原子排水——SCAN 收集所有 delta key，Lua 脚本读取后立即删除
        // 修复：排水 + WAL 保护（合并了上一轮未确认的残留快照，不会丢失）
//        Map<String, Integer> deltas = commonCacheManager.drainCounters(CommonCacheManager.CACHE_TAG_COUNT_DELTA);
        Map<String, Integer> deltas = commonCacheManager.drainCountersWithWal(
                CommonCacheManager.CACHE_TAG_COUNT_DELTA);

        if (deltas.isEmpty()) {
            log.info("syncTagResourceCount: 无待同步 delta，跳过");
            return;
        }

        // Step 2：构建 CASE WHEN SQL（批量更新，避免 N 条 UPDATE）
        try {
            // Step 2：批量写 DB（保留原有事务边界）
            doSyncToDb(deltas);
            // Step 3：写 DB 成功后才确认删除 WAL 快照——这一步之前如果进程崩溃，
            // 下次调度会重新发现快照并重放，deltas 不会丢失（最多重复应用，见下方幂等说明）
            commonCacheManager.ackDrainedCounters(CommonCacheManager.CACHE_TAG_COUNT_DELTA);
            // Step 4：失效热门/标签云缓存（读缓存依赖 resourceCount，同步后数据已变）
            invalidateTagCaches();
        } catch (Exception e) {
            log.error("syncTagResourceCount: 写 DB 失败，WAL 快照保留待下次重放", e);
            throw e;
        }
    }

    /**
     * 同步标签关联资源数（Redis delta → DB）
     */
    @Transactional(rollbackFor = Exception.class)
    protected void doSyncToDb(Map<String, Integer> deltas) {
        StringBuilder caseWhen = new StringBuilder();
        List<Long> tagIds = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : deltas.entrySet()) {
            int delta = entry.getValue();
            if (delta == 0) continue;
            long tagId = Long.parseLong(entry.getKey());
            tagIds.add(tagId);
            caseWhen.append("WHEN ").append(tagId)
                    .append(" THEN GREATEST(0, resourceCount + ").append(delta).append(") ");
        }
        if (!tagIds.isEmpty()) {
            this.update(new LambdaUpdateWrapper<Tag>()
                    .setSql("resourceCount = CASE id " + caseWhen + "END")
                    .in(Tag::getId, tagIds));
            log.info("syncTagResourceCount: 同步 {} 个标签的 resourceCount", tagIds.size());
        }
    }

    /**
     * 更新标签状态
     *
     * @param request 标签状态更新请求
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(TagStatusRequest request) {
        Long id = request.getId();
        Integer status = request.getStatus();
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "标签ID不合法");
        ThrowUtils.throwIf(status == null || (status != 0 && status != 1), ErrorCode.PARAMS_ERROR, "标签状态不合法");

        Tag tag = this.getById(id);
        ThrowUtils.throwIf(tag == null, ErrorCode.NOT_FOUND_ERROR, "标签不存在");

        tag.setStatus(status);
        boolean b = this.updateById(tag);
        ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "更新标签失败");

        // 停用时：删除所有资源类型下该标签的 Redis Set（按已知类型枚举，或用 SCAN 精确删除）
        // 简易方案：删除 resource_tag 中的关联记录，并清理对应 Redis Set
        List<ResourceTag> rts = resourceTagService.list(
                new LambdaQueryWrapper<ResourceTag>().eq(ResourceTag::getTagId, id));
        if (!rts.isEmpty()) {
            // 清理 Redis Set
            Set<String> targetTypes = rts.stream()
                    .map(ResourceTag::getTargetType)
                    .collect(Collectors.toSet());
            targetTypes.forEach(type -> {
                String redisKey = "aiZhiKu:tag:resources:" + id + ":" + type;
                stringRedisTemplate.delete(redisKey);
            });
            // 注意：resource_tag 记录保留（不物理删除），仅让标签在查询中不可见（status=0 已过滤）
        }
        // 同时失效热门/云/列表缓存
        invalidateTagCaches();   // 失效缓存

    }

    // ========= 私有方法 =========

    /**
     * 判断标签是否存在
     *
     * @param name 标签名称
     * @return 是否存在
     */
    private boolean checkTagExist(String name) {
        return this.count(new LambdaQueryWrapper<Tag>()
                .eq(Tag::getName, name)) > 0;
    }

    /**
     * 失效标签读缓存
     * 热门/云/列表数据均依赖 resourceCount 和 status，任何变更后清空对应空间
     */
    private void invalidateTagCaches() {
        // BOTH 策略：同时清 L1（当前 JVM）和 L2（Redis）
        commonCacheManager.invalidateAll(CommonCacheManager.CACHE_TAG_HOT, CacheLevel.BOTH);
        commonCacheManager.invalidateAll(CommonCacheManager.CACHE_TAG_CLOUD, CacheLevel.BOTH);
        commonCacheManager.invalidateAll(CommonCacheManager.CACHE_TAG_LIST, CacheLevel.BOTH);
        // LOCAL 策略：仅清本地
        commonCacheManager.invalidateAll(CommonCacheManager.CACHE_TAG_SUGGEST, CacheLevel.LOCAL);
        commonCacheManager.invalidateAll(CommonCacheManager.CACHE_TAG_RELATED, CacheLevel.LOCAL);
    }


}




