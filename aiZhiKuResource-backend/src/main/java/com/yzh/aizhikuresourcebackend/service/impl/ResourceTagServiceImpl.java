package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagSetRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagsQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceTag;
import com.yzh.aizhikuresourcebackend.domain.entity.Tag;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.mapper.ResourceTagMapper;
import com.yzh.aizhikuresourcebackend.service.ResourceTagService;
import com.yzh.aizhikuresourcebackend.service.TagService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【resource_tag(资源-标签关联表)】的数据库操作Service实现
 * @createDate 2026-06-30 17:36:07
 */
@Service
@Slf4j
public class ResourceTagServiceImpl extends ServiceImpl<ResourceTagMapper, ResourceTag> implements ResourceTagService {

    /**
     * 每个资源最多关联的标签数
     */
    private static final int MAX_TAGS_PER_RESOURCE = 5;

    /**
     * 标签计数 Redis delta 同步参数（与评论点赞同模式）
     */
    private static final int SYNC_INTERVAL_HOURS = 24;
    private static final int TTL_MULTIPLIER = 3;
    private static final Duration TAG_COUNT_TTL = Duration.ofHours(SYNC_INTERVAL_HOURS * TTL_MULTIPLIER);

    @Resource
    private UserService userService;
    @Resource
    private TagService tagService;
    @Resource
    private ResourceRouter resourceRouter;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 置资源的标签（全量替换）
     * 批量删除旧关联 + 批量插入新关联，避免 N+1 ===> 不同于分类，因为一个资源可以有多个标签，所以需要批量操作
     *
     * @param request 设置资源标签请求
     * @param userId  用户id
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setResourceTags(ResourceTagSetRequest request, Long userId) {
        // 1. 参数校验
        Long targetId = request.getTargetId();
        String targetType = request.getTargetType();
        ThrowUtils.throwIf(targetType == null || targetId == null, ErrorCode.PARAMS_ERROR);
        ResourceInfo resourceInfo = resourceRouter.getResourceInfo(targetType, targetId);// 校验资源是否存在
        ThrowUtils.throwIf(resourceInfo == null, ErrorCode.NOT_FOUND_ERROR, "资源不存在");

        // 2. 校验用户是否有权限操作该资源
        ThrowUtils.throwIf(!userId.equals(resourceInfo.getAuthorId()), ErrorCode.NO_AUTH_ERROR);

        // 3. 标签名 归一化
        // 标签名归一化：去空格、去重、限制数量
        List<String> tagNames = request.getTags();
        // ResourceTagServiceImpl：空列表走删除旧关联分支，不提前 return ，不判断.isEmpty()，避免误删
        if (tagNames == null) return; // 无标签，跳过
        List<String> normalizedNames = normalizeTagNames(tagNames);
        if (normalizedNames != null) {
            ThrowUtils.throwIf(normalizedNames.size() > MAX_TAGS_PER_RESOURCE,
                    ErrorCode.PARAMS_ERROR, "每个资源最多 " + MAX_TAGS_PER_RESOURCE + " 个标签");
        }

        // 4. 查询旧的关联
        List<ResourceTag> oldTags = list(
                new LambdaQueryWrapper<ResourceTag>()
                        .eq(ResourceTag::getTargetType, targetType)
                        .eq(ResourceTag::getTargetId, targetId));
        // 批量得到旧 tagId
        Set<Long> oldTagIds = oldTags.stream()
                .map(ResourceTag::getTagId)
                .collect(Collectors.toSet());

        try {
            // 5. 删除旧的关联，物理删除
            if (!oldTagIds.isEmpty()) {
                List<Long> oldIds = oldTags.stream().map(ResourceTag::getId).toList();
                boolean delete = removeByIds(oldIds);
                ThrowUtils.throwIf(!delete, ErrorCode.SYSTEM_ERROR, "删除旧关联失败");
            }
            // 6. 新关联
            // 6.1 更新旧标签计数（Redis delta）
            if (CollUtil.isEmpty(normalizedNames)) {
                // 更新旧标签计数
                oldTagIds.forEach(this::decrementTagCountInRedis);
                recordCoOccurrence(Collections.emptyList());
                return;
            }

            // 6.2 创建新标签并建立关联
            List<ResourceTag> newRecords = new ArrayList<>();
            List<Long> newTagIds = new ArrayList<>();
            for (String tagName : normalizedNames) { // todo 这里可以优化为批量查询，减少数据库访问次数；设置标签正常情况下也就 最多 5 个，性能暂时影响 不大
                Tag tag = findOrCreateTag(tagName, userId);
                ResourceTag rt = new ResourceTag();
                rt.setTargetType(targetType);
                rt.setTargetId(targetId);
                rt.setTagId(tag.getId());
                rt.setUserId(userId);
                newRecords.add(rt);
                newTagIds.add(tag.getId());
            }
            // 6.3 批量插入（MyBatis-Plus saveBatch）
            boolean saveBatch = this.saveBatch(newRecords);
            ThrowUtils.throwIf(!saveBatch, ErrorCode.SYSTEM_ERROR, "插入新关联失败");

            // 7. 更新 Redis 计数 delta
            Set<Long> newTagIdSet = new HashSet<>(newTagIds);
            // 新增的标签：+1
            // 新标签中新增的标签：+1，新标签有旧标签没有的标签：+1
            newTagIdSet.stream().filter(id -> !oldTagIds.contains(id))
                    .forEach(this::incrementTagCountInRedis);
            // 移除的标签：-1
            // 旧标签中移除的标签：-1，旧标签有新标签没有的标签：-1
            oldTagIds.stream().filter(id -> !newTagIdSet.contains(id))
                    .forEach(this::decrementTagCountInRedis);

            // 8. 记录标签共现
            recordCoOccurrence(newTagIds);

            log.info("设置资源标签: {}:{}, tags={}", targetType, targetId, normalizedNames);

        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "资源关联标签失败");
        }
    }

    /**
     * 获取资源的标签
     *
     * @param request 查询资源标签请求
     * @return 标签列表
     */
    @Override
    public List<TagVO> getResourceTags(ResourceTagsQueryRequest request) {

        Long targetId = request.getTargetId();
        String targetType = request.getTargetType();
        ThrowUtils.throwIf(targetType == null || targetId == null, ErrorCode.PARAMS_ERROR);
        ResourceInfo resourceInfo = resourceRouter.getResourceInfo(targetType, targetId);
        ThrowUtils.throwIf(resourceInfo == null, ErrorCode.NOT_FOUND_ERROR, "资源不存在");

        List<ResourceTag> rts = this.list(
                new LambdaQueryWrapper<ResourceTag>()
                        .eq(ResourceTag::getTargetType, targetType)
                        .eq(ResourceTag::getTargetId, targetId));
        if (rts.isEmpty()) return Collections.emptyList();

        List<Long> tagIds = rts.stream()
                .map(ResourceTag::getTagId)
                .collect(Collectors.toList());
        return tagService.listByIds(tagIds).stream()
                .filter(tag -> tag.getStatus() != null && tag.getStatus() == 1) // 过滤掉状态不为 1 的标签
                .map(TagVO::tagToVO)
                .toList();
    }

    /**
     * 按标签搜索资源（单标签 / 多标签 AND 通用）
     * 单标签时 SINTER = SMEMBERS，GROUP BY HAVING COUNT = 1，天然兼容
     * 优先走 Redis Set 交集，降级到 SQL GROUP BY HAVING
     *
     * @param targetType 目标类型
     * @param tagIds     标签id列表
     * @param limit      数量限制
     * @return 资源id列表
     */
    @Override
    public List<Long> searchResourceIdsByTags(String targetType, List<Long> tagIds, int limit) {
        // 1. 参数校验
        if (CollUtil.isEmpty(tagIds)) return Collections.emptyList();

        // 2. 获取标签的资源id列表
        // 2.1 优先走 Redis Set 交集
        String[] keys = tagIds.stream()
                .map(id -> "aiZhiKu:tag:resources:" + id)
                .toArray(String[]::new);

        Set<String> result = null; // 存储结果
        if (keys.length == 1) {
            result = stringRedisTemplate.opsForSet().members(keys[0]);
        } else if (keys.length > 1) {
            result = stringRedisTemplate.opsForSet()
                    .intersect(
                            keys[0],
                            Arrays.asList(keys).subList(1, keys.length)
                    );
        }
        // 如果走 Redis Set 交集，则返回结果
        if (result != null && !result.isEmpty()) {
            return result.stream().map(Long::parseLong).collect(Collectors.toList());
        }

        // 2.2 降级到 SQL GROUP BY HAVING 单标签时 HAVING COUNT = 1 也正确）
        // HAVING COUNT(DISTINCT tag_id)  的语义是：只返回那些在所有指定标签中都出现的资源id，即资源必须同时拥有所有指定的标签。
        /**
         * 完整sql：
         * SELECT target_id FROM resource_tag WHERE target_type = ? AND tag_id IN (?, ?, ?) GROUP BY target_id HAVING COUNT(DISTINCT tag_id) = ?
         *
         * 这个资源分组里，出现的“不同标签数量”必须等于你传入的标签数量。
         * 例如你查 1, 2, 3：
         * 资源 A 有标签 1, 2, 3 → COUNT(DISTINCT tag_id) = 3，符合
         * 资源 B 有标签 1, 2 → COUNT = 2，不符合
         * 资源 C 有标签 1, 2, 3, 4 → 在 WHERE tag_id IN (1,2,3) 后只剩 1,2,3，COUNT = 3，符合
         */
        List<Long> dbResult = this.list(
                new LambdaQueryWrapper<ResourceTag>()
                        .eq(targetType != null, ResourceTag::getTargetType, targetType)
                        .in(ResourceTag::getTagId, tagIds)
                        .groupBy(ResourceTag::getTargetId, ResourceTag::getTargetType)
                        .having("COUNT(DISTINCT tag_id) = ?", tagIds.size())
        ).stream().map(ResourceTag::getTargetId).toList();
        if (limit > 0 && dbResult.size() > limit) {
            dbResult = dbResult.subList(0, limit);
        }
        return dbResult;
    }

    // ============================== 私有方法 ==============================

    /**
     * 创建标签并建立关联 -- 用户
     *
     * @param tagName 标签名
     * @param userId  用户id
     * @return 标签
     */
    private Tag findOrCreateTag(String tagName, Long userId) {
        Tag existing = tagService.getOne(new LambdaQueryWrapper<Tag>()
                .eq(Tag::getName, tagName)
                .eq(Tag::getStatus, 1) // 只考虑正常状态的标签
        );
        if (existing != null) return existing;

        Tag tag = new Tag();
        tag.setName(tagName);
        tag.setSource("user");
        tag.setCreatorId(userId);
        tag.setIsOfficial(0); // 用户创建的标签默认不是官方标签
        tag.setStatus(0); // 默认待审核 todo 后续引入全局的 审核 机制再调整
        tag.setResourceCount(0);
        try {
            tagService.save(tag);
        } catch (DuplicateKeyException e) {
            // 并发场景：另一个请求已创建，重查
            return tagService.getOne(new LambdaQueryWrapper<Tag>().eq(Tag::getName, tagName));
        }
        return tag;
    }

    /**
     * 记录标签共现关系
     * * 记录标签共现（两个标签同时出现在一个资源上）
     * * 使用有序 pair 避免重复：key = tag:co:{smallId}:{bigId}
     *
     * @param tagIds 标签id
     */
    // todo 优化，现在是 n² 时间复杂度，可以优化为 nlogn
    private void recordCoOccurrence(List<Long> tagIds) {
        if (tagIds == null || tagIds.size() < 2) return;
        for (int i = 0; i < tagIds.size(); i++) {
            for (int j = i + 1; j < tagIds.size(); j++) {
                long small = Math.min(tagIds.get(i), tagIds.get(j));
                long big = Math.max(tagIds.get(i), tagIds.get(j));
                String key = "aiZhiKu:tag:co:" + small + ":" + big;
                stringRedisTemplate.opsForValue().increment(key);
                setExpireIfNeeded(key);
            }
        }
    }


    /**
     * 标签名归一化
     * 去空格、去重、限制数量
     *
     * @param tagNames 标签名
     * @return 归一化后的标签名
     */
    private List<String> normalizeTagNames(List<String> tagNames) {
        if (tagNames == null) return Collections.emptyList();
        return tagNames.stream()
                .map(String::trim)
                .filter(StrUtil::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * Redis 计数 delta（INCR/DECR + TTL，与评论点赞同模式）
     * 定时任务同步到 DB 后删除 key
     */
    private void incrementTagCountInRedis(Long tagId) {
        String key = "aiZhiKu:tag:count:" + tagId;
        stringRedisTemplate.opsForValue().increment(key);
        setExpireIfNeeded(key);
    }

    private void decrementTagCountInRedis(Long tagId) {
        String key = "aiZhiKu:tag:count:" + tagId;
        stringRedisTemplate.opsForValue().decrement(key);
        setExpireIfNeeded(key);
    }

    private void setExpireIfNeeded(String key) {
        Long ttl = stringRedisTemplate.getExpire(key);
        if (ttl != null && ttl < 0) {
            stringRedisTemplate.expire(key, TAG_COUNT_TTL);
        }
    }

}




