package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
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
import com.yzh.aizhikuresourcebackend.mapper.TagMapper;
import com.yzh.aizhikuresourcebackend.service.ResourceTagService;
import com.yzh.aizhikuresourcebackend.service.TagService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.utils.JsonUtils;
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

    @Resource
    private UserService userService;

    @Resource
    @Lazy
    private ResourceTagService resourceTagService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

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

        try {
            boolean remove = this.removeById(id);
            ThrowUtils.throwIf(!remove, ErrorCode.SYSTEM_ERROR, "标签删除失败");
            // todo 删除标签关联的资源标签关系表数据
            LambdaQueryWrapper<ResourceTag> eq = new LambdaQueryWrapper<ResourceTag>()
                    .eq(ResourceTag::getTagId, id);
            long count = resourceTagService.count(eq);
            if (count > 0) {
                resourceTagService.remove(eq);
            }
        } catch (Exception e) {
            log.error("删除标签失败: id={}, name={}", id, tag.getName(), e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "标签删除失败");
        }

        // todo 清理 Redis
        String key = "aiZhiKu:tag:count:" + id;
        stringRedisTemplate.delete(key);
        log.info("删除标签: id={}, name={}", id, tag.getName());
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
     * @param request 搜索条件
     * @return 标签列表
     */
    @Override
    public Page<TagVO> listTagsVO(TagQueryRequest request) {
        QueryWrapper<Tag> queryWrapper = getQueryWrapper(request);
        queryWrapper.eq("status", 1) // 只查询启用的标签
                .orderByDesc("isOfficial")
                .orderByDesc("resourceCount");
        Page<Tag> page = this.page(new Page<>(request.getCurrent(), request.getPageSize()), queryWrapper);
        List<Tag> tagList = page.getRecords();

        if (tagList.isEmpty()) {
            return new Page<>(request.getCurrent(), request.getPageSize(), 0);
        }

        List<TagVO> tagVOList = tagList.stream().map(TagVO::tagToVO).toList();
        Page<TagVO> voPage = new Page<>(request.getCurrent(), request.getPageSize(), page.getTotal());
        voPage.setRecords(tagVOList);
        return voPage;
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

        String cacheKey = "aiZhiKu:tag:hot:" + (targetType != null ? targetType : "all") + ":" + limit;

        // 强制刷新时先清缓存
        if (noCache) {
            stringRedisTemplate.delete(cacheKey);
        } else {
            String cached = stringRedisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                List<Long> ids = JsonUtils.parseArray(cached, Long.class);
                if (CollUtil.isNotEmpty(ids)) {
                    List<Tag> cachedTags = this.listByIds(ids);
                    if (!cachedTags.isEmpty()) {
                        return cachedTags;
                    }
                    stringRedisTemplate.delete(cacheKey);
                }
            }
        }

        List<Tag> tags = this.list(new LambdaQueryWrapper<Tag>()
                        .eq(Tag::getStatus, 1)
                        .orderByDesc(Tag::getResourceCount)
                        .last("LIMIT " + limit));

        // 缓存 24 小时
        List<Long> ids = tags.stream()
                .map(Tag::getId)
                .collect(Collectors.toList());
        stringRedisTemplate.opsForValue().set(cacheKey, JsonUtils.toJson(ids), Duration.ofHours(24));

        return tags;
    }
    @Override
    public List<TagVO> getHotTagsVO(String targetType, int limit, boolean noCache) {

        String cacheKey = "aiZhiKu:tag:hot:" + (targetType != null ? targetType : "all") + ":" + limit;

        // 强制刷新时先清缓存
        if (noCache) {
            stringRedisTemplate.delete(cacheKey);
        } else {
            String cached = stringRedisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                List<Long> ids = JsonUtils.parseArray(cached, Long.class);
                if (CollUtil.isNotEmpty(ids)) {
                    List<TagVO> cachedTags = this.listByIds(ids).stream().map(TagVO::tagToVO).toList();
                    if (!cachedTags.isEmpty()) {
                        return cachedTags;
                    }
                    stringRedisTemplate.delete(cacheKey);
                }
            }
        }

        List<TagVO> tags = this.list(new LambdaQueryWrapper<Tag>()
                .eq(Tag::getStatus, 1)
                .orderByDesc(Tag::getResourceCount)
                .last("LIMIT " + limit))
                .stream()
                .map(TagVO::tagToVO)
                .toList();

        // 缓存 24 小时
        List<Long> ids = tags.stream()
                .map(TagVO::getId)
                .collect(Collectors.toList());
        stringRedisTemplate.opsForValue().set(cacheKey, JsonUtils.toJson(ids), Duration.ofHours(24));

        return tags;
    }
    /**
     * 搜索标签（输入联想）
     * 用户输入前缀，返回匹配的标签列表
     *
     * @param prefix 前缀
     * @param limit 数量限制
     * @return 匹配的标签列表
     */
    @Override
    public List<TagVO> suggestTags(String prefix, int limit) {
        // 输入为空，返回空列表
        if (StrUtil.isBlank(prefix)) return Collections.emptyList();
        // 归一化：去前后空格
        prefix = prefix.trim();

        // 构建查询
        List<Tag> tagList = this.list(new LambdaQueryWrapper<Tag>()
                .likeRight(Tag::getName, prefix)
                .eq(Tag::getStatus, 1)
                .orderByDesc(Tag::getResourceCount)
                .last("LIMIT " + limit));
        return tagList.stream().map(TagVO::tagToVO).toList();
    }

    /**
     * 标签云数据 -- 管理员
     * 返回标签列表 + 权重（用于前端标签云展示）
     *
     * @param targetType 目标类型
     * @param limit 数量限制
     * @return 标签云数据列表
     */
    @Override
    public List<TagCloudVO> getTagCloud(String targetType, int limit) {
        // todo 可以考虑缓存，因为标签数据不会频繁变动，且标签数量不会很多
        List<Tag> tags = this.list(new LambdaQueryWrapper<Tag>()
                .eq(Tag::getStatus, 1)
                .gt(Tag::getResourceCount, 0)
                .orderByDesc(Tag::getResourceCount)
                .last("LIMIT " + limit));

        int maxCount = tags.stream().mapToInt(Tag::getResourceCount).max().orElse(1);
        return tags.stream().map(tag -> {
            TagCloudVO vo = new TagCloudVO();
            vo.setId(tag.getId());
            vo.setName(tag.getName());
            vo.setColor(tag.getColor());
            vo.setCount(tag.getResourceCount());
            vo.setWeight(Math.max(1, (int) Math.ceil(tag.getResourceCount() * 10.0 / maxCount)));
            return vo;
        }).collect(Collectors.toList());
    }

    /**
     * 获取相关标签 -- 用户端
     * <p>
     * 使用的是 标签 共现矩阵 来完成
     *
     * @param tagId 标签ID
     * @param limit 数量限制
     * @return 相关标签列表
     */
    @Override
    public List<TagVO> getRelatedTags(Long tagId, int limit) {
        // 优先从 Redis 缓存读取，缓存未命中查 DB
        // 搜索 tagId 作为 smallId 的情况
        Set<String> keys1 = stringRedisTemplate.keys("aiZhiKu:tag:co:" + tagId + ":*");
        // 搜索 tagId 作为 bigId 的情况
        Set<String> keys2 = stringRedisTemplate.keys("aiZhiKu:tag:co:*:" + tagId);

        Set<String> allKeys = new HashSet<>();
        if (CollUtil.isNotEmpty(keys1)) allKeys.addAll(keys1);
        if (CollUtil.isNotEmpty(keys2)) allKeys.addAll(keys2);
        if (allKeys.isEmpty()) return Collections.emptyList();

        // 解析共现次数，提取另一个 tagId，排序取 Top N
        String tagIdStr = String.valueOf(tagId);
        List<Map.Entry<String, Long>> sorted = allKeys.stream()
                .map(key -> {
                    String val = stringRedisTemplate.opsForValue().get(key);
                    long count = val != null ? Long.parseLong(val) : 0;
                    // key = "tag:co:{id1}:{id2}"，取不是自己的那个
                    // parts: [aiZhiKu, tag, co, smallId, bigId]
                    String[] parts = key.split(":");
                    String otherTagId = parts[3].equals(tagIdStr) ? parts[4] : parts[3];
                    return Map.entry(otherTagId, count);
                })
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(limit)
                .toList();

        List<Long> tagIds = sorted.stream()
                .map(e -> Long.parseLong(e.getKey()))
                .collect(Collectors.toList());
        return this.listByIds(tagIds).stream().map(TagVO::tagToVO).toList();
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
        queryWrapper.like(StrUtil.isNotBlank(color), "color", color);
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
     *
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
                new LambdaQueryWrapper<ResourceTag>().eq(ResourceTag::getTagId, tagId));
        if (!rts.isEmpty()) {
            String[] values = rts.stream()
                    .map(rt -> String.valueOf(rt.getTargetId()))
                    .toArray(String[]::new);
            stringRedisTemplate.opsForSet().add(key, values);
            stringRedisTemplate.expire(key, Duration.ofHours(24));
        }
    }

    // ==================== 定时任务 ====================

    /**
     * 定时同步标签关联资源数（Redis delta → DB）
     * 每24小时执行，使用 CASE WHEN 批量更新
     */
    @Override
    @Scheduled(fixedRate = 86400000)
    @Transactional(rollbackFor = Exception.class)
    public void syncTagResourceCount() {
        // 1. 扫描 Redis 中的 tag:count:* delta keys
        Set<String> keys = stringRedisTemplate.keys("aiZhiKu:tag:count:*");
        if (CollUtil.isEmpty(keys)) return;

        // 2. 批量读取 delta 值
        List<String> keyList = new ArrayList<>(keys);
        List<String> deltas = stringRedisTemplate.opsForValue().multiGet(keyList);
        if (deltas == null) return;

        // 3. 构建 CASE WHEN SQL 批量更新
        StringBuilder caseWhen = new StringBuilder();
        List<Long> tagIds = new ArrayList<>();
        for (int i = 0; i < keyList.size(); i++) {
            String key = keyList.get(i);
            String deltaStr = deltas.get(i);
            if (deltaStr == null || "0".equals(deltaStr)) continue;

            long tagId = Long.parseLong(key.replace("aiZhiKu:tag:count:", ""));
            int delta = Integer.parseInt(deltaStr);
            tagIds.add(tagId);
            caseWhen.append("WHEN ").append(tagId).append(" THEN resourceCount + ").append(delta).append(" ");
        }

        if (!tagIds.isEmpty()) {
            String sql = "resourceCount = CASE id " + caseWhen + "END";
            this.update(new LambdaUpdateWrapper<Tag>()
                    .setSql(sql)
                    .in(Tag::getId, tagIds));
            log.info("同步标签计数: 更新了 {} 个标签", tagIds.size());
        }

        // 4. 删除已同步的 delta keys
        stringRedisTemplate.delete(keyList);

        // 5. 清除热门标签缓存
        Set<String> hotKeys = stringRedisTemplate.keys("aiZhiKu:tag:hot:*");
        if (CollUtil.isNotEmpty(hotKeys)) {
            stringRedisTemplate.delete(hotKeys);
        }
    }

    /**
     * 定时重建 Redis Set（aiZhiKu:tag:resources:{tagId}）
     * 每小时执行，供快速集合运算
     */
    @Override
    @Scheduled(fixedRate = 3600000)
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

        // todo 暂时软禁用，待完善 禁用之后 缓存变化和对应资源记录变化
//       if (status == 0) {
//           // 表示停用，要删除标签关联的资源 ID 集合（Redis Set，24h TTL）
//           stringRedisTemplate.delete("aiZhiKu:tag:resources:" + id);
//           // 删除数据库中 resource_tag 表中该标签的关联
//           resourceTagService.remove(new LambdaQueryWrapper<ResourceTag>()
//                   .eq(ResourceTag::getTagId, id));
//       }
        tag.setStatus(status);
        boolean b = this.updateById(tag);
        ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "更新标签失败");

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

}




