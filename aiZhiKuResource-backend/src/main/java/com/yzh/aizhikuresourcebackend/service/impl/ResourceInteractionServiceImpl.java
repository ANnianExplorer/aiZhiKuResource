package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.*;
import com.yzh.aizhikuresourcebackend.domain.entity.FavoriteFolder;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInfo;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInteraction;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.InteractionTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.*;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.folder.LikerInfoFromUser;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.mapper.ResourceInteractionMapper;
import com.yzh.aizhikuresourcebackend.service.FavoriteFolderService;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.service.ResourceInteractionService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager.CacheLevel;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【resource_interaction(资源互动表（点赞+收藏，物理删除）)】的数据库操作Service实现
 * @createDate 2026-06-23 15:45:42
 *
 * // todo 目前默认 资源是 审核通过的，后续 加入 审核 模块之后 需要修改，判断 资源是否是审核通过的
 */
@Service
@Slf4j
public class ResourceInteractionServiceImpl extends ServiceImpl<ResourceInteractionMapper, ResourceInteraction> implements ResourceInteractionService {

    @Resource
    private PictureService pictureService;

    @Resource
    private UserService userService;

    @Resource
    private FavoriteFolderService favoriteFolderService;

    @Resource
    private CommonCacheManager commonCacheManager;

    @Resource
    private ResourceRouter resourceRouter;

    // TTL 常量
    private static final long LIKE_COUNT_CACHE_HOURS = 2L;   // 2 小时快照
    private static final Duration INTERACTION_DELTA_TTL = Duration.ofHours(2);

    /**
     * 点赞/取消点赞
     *
     * @param userId      用户ID
     * @param request     点赞请求参数
     * @param ip          用户IP地址
     * @param userAgent   用户浏览器信息
     * @return 返回操作是否成功
     */
    @Override
    @Transactional
    public boolean toggleLike(Long userId, InteractionLikeRequest request, String ip, String userAgent) {
        // 1. 校验参数
        Long targetId = request.getTargetId();// 资源ID
        String targetType = request.getTargetType(); // 资源类型
        ThrowUtils.throwIf(targetId == null || targetType == null, ErrorCode.PARAMS_ERROR);
        // 添加资源有效性校验
        ThrowUtils.throwIf(!resourceRouter.isResourceValid(targetType, targetId), ErrorCode.NOT_FOUND_ERROR, "资源不存在");

        // 2. 判断是否已点赞
        ResourceInteraction existing = getInteraction(userId, targetType, targetId, InteractionTypeEnum.LIKE);
        if (existing != null) {
            // 已经点赞了，那么就是取消点赞操作
            boolean b = removeById(existing.getId());
            ThrowUtils.throwIf(!b, ErrorCode.SYSTEM_ERROR, "取消点赞失败");
            // 取消点赞成功，那就减去 redis 记录的点赞数
            decrementCount(targetType, targetId, InteractionTypeEnum.LIKE.getValue());
            return false;
        }

        // 3. 点赞操作
        ResourceInteraction interaction = new ResourceInteraction();
        BeanUtils.copyProperties(request, interaction);
        interaction.setUserId(userId);
        interaction.setInteractionType(InteractionTypeEnum.LIKE.getValue());
        // 目前 默认 web
        // todo 后续再扩展为 app，而且这里 和 登录验证的 deviceId  一致
        interaction.setSource("web");
        interaction.setIp(ip);
        interaction.setUserAgent(userAgent);
        try {
            this.save(interaction);
        } catch (DuplicateKeyException e) {
            // 并发场景：另一个请求已插入，忽略
            log.warn("并发点赞冲突，忽略: userId={}, target={}:{}", userId, targetType, targetId);
            return true;
        }
        // 点赞成功，计数，添加 redis 缓存
        incrementCount(targetType, targetId, InteractionTypeEnum.LIKE.getValue());
        log.info("点赞: userId={}, target={}:{}", userId, targetType, targetId);
        return true;
    }

    /**
     * 收藏/取消收藏
     *
     * @param userId      用户ID
     * @param request     收藏请求参数
     * @param ip          用户IP地址
     * @param userAgent   用户浏览器信息
     * @return 返回操作是否成功
     */
    @Override
    @Transactional
    public boolean toggleFavorite(Long userId, InteractionFavoriteRequest request, String ip, String userAgent) {
        // 1. 校验参数
        Long targetId = request.getTargetId();// 源ID
        String targetType = request.getTargetType(); // 资源类型
        Long folderId = request.getFolderId();// 收藏夹ID
        ThrowUtils.throwIf(targetId == null || targetType == null, ErrorCode.PARAMS_ERROR, "参数不能为空");

        // 添加资源有效性校验
        ThrowUtils.throwIf(!resourceRouter.isResourceValid(targetType, targetId), ErrorCode.NOT_FOUND_ERROR, "资源不存在");

        // 2. 判断是否已收藏
        ResourceInteraction existing = getInteraction(userId, targetType, targetId, InteractionTypeEnum.FAVORITE);

        // 2.2 如果已收藏，则取消收藏
        if (existing != null) {
            // 同时更新相关 收藏夹 内的资源和计数
            // 删除收藏夹中收藏的资源
            // 这里不需要看是不是默认收藏夹，因为取消收藏时，资源一定在某个收藏夹中，所以直接减去 1 就行了
            boolean b1 = deleteInFolder(existing);

            // 删除 互动表 中的收藏记录
            boolean b2 = this.removeById(existing.getId());
            ThrowUtils.throwIf(!b1 || !b2, ErrorCode.SYSTEM_ERROR, "取消收藏失败");

            // 减少 互动 redis 计数
            decrementCount(targetType, targetId, InteractionTypeEnum.FAVORITE.getValue());
            return false;
        }
        // 3. 收藏
        // 这里就需要判断是否是有收藏夹，而且还要看是否是默认收藏夹
        Long actualFolderId = ensureFolder(userId, request.getFolderId());

        // 4. 保存收藏 到 互动表
        ResourceInteraction interaction = new ResourceInteraction();
        interaction.setTargetType(targetType);
        interaction.setTargetId(targetId);
        interaction.setInteractionType(InteractionTypeEnum.FAVORITE.getValue());
        interaction.setUserId(userId);
        interaction.setFolderId(actualFolderId);
        interaction.setSource("web");
        interaction.setIp(ip);
        interaction.setUserAgent(userAgent);
        try {
            this.save(interaction);
            // 增加收藏夹资源计数
            favoriteFolderService.lambdaUpdate()
                    .eq(FavoriteFolder::getId,
                            actualFolderId)
                    .setSql("resourceCount = resourceCount + 1")
                                    .update();
            incrementCount(targetType, targetId, InteractionTypeEnum.FAVORITE.getValue());
        } catch (DuplicateKeyException e) {
            log.warn("并发收藏冲突，忽略: userId={}, target={}:{}", userId, targetType, targetId);
            return true;
        }
        return true;
    }


    /**
     * 查询当前用户对某资源的互动状态
     *
     * @param userId  用户ID
     * @param request 互动状态请求参数
     * @return 返回互动状态信息
     */
    @Override
    public InteractionStatusVO getStatus(Long userId, InteractionStatusRequest request) {
        // 1. 校验参数
        String targetType = request.getTargetType();
        Long targetId = request.getTargetId();
        ThrowUtils.throwIf(targetId == null || targetType == null, ErrorCode.PARAMS_ERROR, "参数不能为空");

        // 2. 查询互动状态
        InteractionStatusVO status = new InteractionStatusVO();
        status.setLiked(getInteraction(userId, targetType, targetId, InteractionTypeEnum.LIKE) != null);
        status.setFavorited(getInteraction(userId, targetType, targetId, InteractionTypeEnum.FAVORITE) != null);

        // 3. 获取 总计数 情况，需要注意的是，这里的计数是一个热点数据，直接从 Redis 读取，如果 Redis 无值，则回源 DB，并且写回 Redis，避免每次都访问 DB
        // 计数从 Redis 读取，Redis 无值时回源 DB
        status.setLikeCount(getCountFromRedisOrDb(targetType, targetId, InteractionTypeEnum.LIKE.getValue(), 0).total);
        status.setFavoriteCount(getCountFromRedisOrDb(targetType, targetId, InteractionTypeEnum.FAVORITE.getValue(), 0).total);

        return status;
    }

    /**
     * 我的点赞历史（用户可见）
     *
     * @param userId  用户ID
     * @param request 我的点赞历史查询请求参数
     * @return 互动列表
     */
    @Override
    public Page<MyLikeVO> getMyLikes(Long userId, MyLikeQueryRequest request) {
        // 1. 得到参数
        String searchText = request.getSearchText();
        String targetType = request.getTargetType();

        // 2. 构建查询条件
        LambdaQueryWrapper<ResourceInteraction> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ResourceInteraction::getUserId, userId)
                .eq(ResourceInteraction::getInteractionType, InteractionTypeEnum.LIKE.getValue());

        return getMyInteractionVOPage(queryWrapper, targetType, searchText, request.getCurrent(), request.getPageSize(), MyLikeVO::new);
    }

    /**
     * 我的收藏历史（用户可见）
     *
     * @param userId  用户ID
     * @param request 我的收藏历史查询请求参数
     * @return 互动列表
     */
    @Override
    public Page<MyFavoriteVO> getMyFavorites(Long userId, MyFavoriteQueryRequest request) {
        // 1. 得到参数
        String targetType = request.getTargetType();
        Long folderId = request.getFolderId();
        String searchText = request.getSearchText();

        // 构建查询条件
        // 前端的收藏页面就是根据 folderId 来查询的，所以这里需要根据 folderId 来查询
        // 默认点开页面的第一个收藏夹是默认收藏夹
        LambdaQueryWrapper<ResourceInteraction> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ResourceInteraction::getUserId, userId)
                .eq(ResourceInteraction::getInteractionType, InteractionTypeEnum.FAVORITE.getValue())
                .eq(folderId != null, ResourceInteraction::getFolderId, folderId);

        // 5. 得到结果
        return getMyInteractionVOPage(queryWrapper, targetType, searchText, request.getCurrent(), request.getPageSize(), MyFavoriteVO::new);
    }

    /**
     * 获取我的收藏/点赞列表的 VO 页面
     *
     * @param queryWrapper 查询条件
     * @param targetType   目标类型
     * @param searchText   搜索文本
     * @param current      当前页码
     * @param pageSize     每页大小
     * @param voSupplier   VO 创建函数
     * @param <T>          VO 类型
     * @return 分页的 VO 列表
     */
    private <T extends BaseInteractionVO> Page<T> getMyInteractionVOPage(
            LambdaQueryWrapper<ResourceInteraction> queryWrapper,
            String targetType, String searchText,
            int current, int pageSize,
            Supplier<T> voSupplier  // 用于创建具体 VO 实例
    ) {
        Page<ResourceInteraction> page = null;
        // 1. 根据参数 判断 是否需要查询收藏夹
        // 1.1 参数全为空，说明查看全部的收藏资源
        if (targetType == null && searchText == null) {
            // 查询全部收藏资源
            // 排序
            queryWrapper.orderByDesc(ResourceInteraction::getCreateTime);// 按照创建时间倒序排列
            page = this.page(new Page<>(current, pageSize), queryWrapper);
        } else {
            // 1.2 参数不全为空，说明需要根据条件查询收藏资源
            queryWrapper.eq(targetType != null, ResourceInteraction::getTargetType, targetType);
            if (searchText != null) {
                // 模糊搜索资源名称或简介
                List<Long> matchIds = resourceRouter.searchResourceIds(targetType, searchText);
                if (matchIds.isEmpty()) {
                    return new Page<>(current, pageSize, 0);
                }
                queryWrapper.in(ResourceInteraction::getTargetId, matchIds);
            }
            // 排序
            queryWrapper.orderByDesc(ResourceInteraction::getCreateTime);// 按照创建时间倒序排列
            page = this.page(new Page<>(current, pageSize), queryWrapper);
        }
        // 2. 得到数据
        List<ResourceInteraction> resourceInteractions = page.getRecords();
        Page<T> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        // 3. 获得资源信息
        // 根据 targetType 分组，每组批量查一次
        Map<String, Set<Long>> groupIdsMap = resourceInteractions.stream()
                .collect(Collectors.groupingBy(
                        ResourceInteraction::getTargetType,
                        Collectors.mapping(ResourceInteraction::getTargetId, Collectors.toSet())
                ));
        // 定义批量获取资源信息的 Map，键是 targetType，值是 Map<Long, ResourceInfo>
        Map<String, Map<Long, ResourceInfo>> infoMap = new HashMap<>();

        // 遍历分组，批量获取资源信息
        groupIdsMap.forEach((type, ids) ->
                // 通过 resourceRouter 这个门面模式的路由器，去调用对应的资源服务，批量获取资源信息
                infoMap.put(type, resourceRouter.getResourceInfoBatch(type, ids))
        );
        // 4. 填充数据，转为 VO
        return voPage.setRecords(
                resourceInteractions
                        .stream()
                        .map(ri -> {
                            T vo = voSupplier.get();
                            vo.setId(ri.getId());
                            vo.setTargetType(ri.getTargetType());
                            vo.setTargetId(ri.getTargetId());
                            vo.setCreateTime(ri.getCreateTime());

                            // 只有收藏才设置 folderId
                            if (vo instanceof MyFavoriteVO favoriteVo) {
                                favoriteVo.setFolderId(ri.getFolderId());
                            }

                            // 填充资源信息
                            ResourceInfo info = infoMap
                                    .getOrDefault(ri.getTargetType(), Collections.emptyMap())
                                    .get(ri.getTargetId());
                            if (info != null) {
                                vo.setTargetTitle(info.getTitle());
                                vo.setTargetThumbnail(info.getThumbnail());
                                vo.setTargetFileFormat(info.getFileFormat());
                            }
                            return vo;
                        }).collect(Collectors.toList())
        );
    }

    /**
     * 点赞用户列表
     *
     * @param userId（资源所属用户ID）
     * @param request          点赞用户查询请求参数
     * @return 分页的点赞用户列表
     */
    @Override
    public Page<LikerVO> getLikers(Long userId, LikerQueryRequest request) {
        // 1. 校验参数
        String targetType = request.getTargetType();
        Long targetId = request.getTargetId();
        int current = request.getCurrent();
        int pageSize = request.getPageSize();

        // 1.1 判空
        ThrowUtils.throwIf(targetType == null || targetId == null, ErrorCode.PARAMS_ERROR);

        // 1.2 查询者必须是资源所属用户，才能查看谁赞了某资源
        ResourceInfo resourceInfo = resourceRouter.getResourceInfo(targetType, targetId);
        if (resourceInfo == null || ObjectUtil.notEqual(resourceInfo.getAuthorId(), userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "无权限查看谁赞了某资源");
        }
        // 拿到了资源信息 resourceInfo，说明资源存在且有效
        // 2. 构建查询条件
        LambdaQueryWrapper<ResourceInteraction> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ResourceInteraction::getTargetType, targetType)
                .eq(ResourceInteraction::getTargetId, targetId)
                .eq(ResourceInteraction::getInteractionType, InteractionTypeEnum.LIKE.getValue())
                .select(ResourceInteraction::getId, ResourceInteraction::getUserId, ResourceInteraction::getCreateTime)
                .orderByDesc(ResourceInteraction::getCreateTime);

        // 3. 执行查询
        // 使用 mp 的分页能力
        Page<Map<String, Object>> mapPage = this.baseMapper.selectMapsPage(new Page<>(current, pageSize), queryWrapper);
        // 得到的是 id 和 userId 的 Map 列表
        List<Map<String, Object>> likerMaps = mapPage.getRecords();
        // 要得到 用户id 列表
        Set<Long> userIdSet = likerMaps.stream()
                .map(map -> Long.parseLong(map.get("userId").toString()))
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toSet());
        // 获得用户 昵称，头像
        Map<Long, LikerInfoFromUser> userInfoMap =
                userService.listByIds(userIdSet)
                        .stream()
                        .collect(Collectors.toMap(
                                User::getId,
                                user -> {
                                    LikerInfoFromUser info = new LikerInfoFromUser();
                                    info.setUserName(user.getUserName());
                                    info.setUserAvatar(user.getUserAvatar());
                                    return info;
                                }
                        ));

        // 4. 填充数据，转为 VO
        Page<LikerVO> voPage = new Page<>(current, pageSize,  mapPage.getTotal());

        return voPage.setRecords(
                likerMaps
                        .stream()
                        .map(map -> {
                            LikerVO vo = new LikerVO();
                            vo.setId(Long.parseLong(map.get("id").toString()));
                            Long likerUserId = Long.parseLong(map.get("userId").toString());
                            vo.setUserId(likerUserId);
                            Object createTimeObj = map.get("createTime");
                            if (createTimeObj instanceof LocalDateTime ldt) {
                                vo.setCreateTime(Date.from(ldt.atZone(ZoneId.systemDefault()).toInstant()));
                            }
                            // 填充用户信息
                            if (userInfoMap.containsKey(likerUserId)) {
                                BeanUtils.copyProperties(userInfoMap.get(likerUserId), vo);
                            }
                            return vo;
                        }).collect(Collectors.toList())
        );
    }
    // ====== 管理员 统计 相关 ======
    /**
     * 单个资源互动统计
     *
     * @param request 统计请求参数
     * @return 资源互动统计信息
     */
    @Override
    public ResourceInteractionStatsVO getResourceStats(InteractionStatusRequest request) {
        // 参数
        String targetType = request.getTargetType();
        Long targetId = request.getTargetId();
        ResourceInteractionStatsVO vo = new ResourceInteractionStatsVO();

        // todo 综合热度 后续实现

        // 填充资源基础信息
        vo.setTargetType(targetType);
        vo.setTargetId(targetId);
        ResourceInfo resourceInfo = resourceRouter.getResourceInfo(targetType, targetId);
        if (resourceInfo != null) {
            vo.setTargetTitle(resourceInfo.getTitle());
            vo.setTargetThumbnail(resourceInfo.getThumbnail());
            vo.setUserId(resourceInfo.getAuthorId());
            User user = userService.getById(resourceInfo.getAuthorId());
            if (user != null) {
                vo.setAuthorName(user.getUserName());
            }
        }

        // 互动计数
        vo.setLikeCount(getCountFromRedisOrDb(targetType, targetId, InteractionTypeEnum.LIKE.getValue(), 0).total);
        vo.setFavoriteCount(getCountFromRedisOrDb(targetType, targetId, InteractionTypeEnum.FAVORITE.getValue(), 0).total);

        // 最近七天的 新增点赞
        vo.setRecentLikeCount(getCountFromRedisOrDb(targetType, targetId, InteractionTypeEnum.LIKE.getValue(), 7).recent);
        vo.setRecentFavoriteCount(getCountFromRedisOrDb(targetType, targetId, InteractionTypeEnum.FAVORITE.getValue(), 7).recent);
        // todo 评论后续实现

        return vo;
    }

    /**
     * 资源互动统计分页列表（支持排序）
     *
     * @param request 统计请求参数
     * @return 分页的资源互动统计列表
     */
    @Override
    public Page<ResourceInteractionStatsVO> getResourceStatsPage(InteractionQueryRequest request) {
        // 1. 构建查询条件
        QueryWrapper<ResourceInteraction> queryWrapper = getQueryWrapper(request);

        // 2. 资源列表里面，有重复的内容（看看改成根据资源id去重）
        // SQL : SELECT targetType, targetId FROM resource_interaction GROUP BY targetType, targetId ORDER BY MAX(createTime) DESC
        queryWrapper
                .select("targetType", "targetId")  // 只查分组字段，避免 only_full_group_by 报错
                .groupBy("targetType", "targetId") // 聚合资源，保证唯一
                .orderByDesc("MAX(createTime)");    // 按照最新互动时间倒序排列

        // 原方案：直接分页查询（未去重，同一资源会出现多行）
        // Page<ResourceInteraction> page = this.page(new Page<>(request.getCurrent(), request.getPageSize()), queryWrapper);
        // 3. 手动分页 （因为 Group By 后的 this.page() 的count 会多算）
        int current = request.getCurrent();
        int pageSize = request.getPageSize();

        // 3.1 原方案：selectCount + GROUP BY → 报错 TooManyResultsException（selectCount 返回多行）
        // Long totalCount = this.baseMapper.selectCount(
        //         getQueryWrapper(request).groupBy("targetType", "targetId")
        // );

        // 完整的 分页 sql 语句： SELECT * FROM resource_interaction GROUP BY targetType, targetId LIMIT 10 OFFSET 0
        // queryWrapper.last("LIMIT " + pageSize + " OFFSET " + (current - 1) * pageSize);
        // List<ResourceInteraction> interactionList = this.baseMapper.selectList(queryWrapper);

        // 3.2 新方案：查全部分组结果，Java 层分页
        List<ResourceInteraction> allGrouped = this.list(queryWrapper);
        long totalCount = allGrouped.size();

        // 4. 从分组结果中取当前页
        int fromIndex = (current - 1) * pageSize;
        int toIndex = Math.min(fromIndex + pageSize, allGrouped.size());
        List<ResourceInteraction> interactionList = (fromIndex < allGrouped.size()) ? allGrouped.subList(fromIndex, toIndex) : List.of();

        // 5. 列表里面不传 其他信息，其他信息根据 id 查询详细信息
        // 按 targetType 分组批量查询
        Map<String, Set<Long>> groupAdminMap = interactionList.stream()
                        .collect(Collectors.groupingBy(
                                ResourceInteraction::getTargetType,
                                Collectors.mapping(ResourceInteraction::getTargetId, Collectors.toSet())
                        ));
        Map<String, Map<Long, ResourceInfo>> infoMap = new HashMap<>();
        groupAdminMap.forEach((type, ids) ->
                infoMap.put(type, resourceRouter.getResourceInfoBatch(type, ids))
        );

        // 6. 然后填充 VO
        List<ResourceInteractionStatsVO> interactionStatsVOS
                = interactionList.stream()
                .map(ri -> {
                    ResourceInteractionStatsVO vo = new ResourceInteractionStatsVO();
                    // 原方案：BeanUtils.copyProperties(ri, vo); — GROUP BY 后其他字段值不确定，只使用 targetType 和 targetId
                    vo.setTargetType(ri.getTargetType());
                    vo.setTargetId(ri.getTargetId());
                    ResourceInfo resourceInfo =
                            infoMap.getOrDefault(
                                            ri.getTargetType(),
                                            Collections.emptyMap()
                                    )
                                    .get(ri.getTargetId());
                    if (resourceInfo != null) {
                        vo.setTargetTitle(resourceInfo.getTitle());
                        vo.setTargetThumbnail(resourceInfo.getThumbnail());
                        vo.setUserId(resourceInfo.getAuthorId());
                    }
                    // 使用每行自身的 targetType/targetId 查询互动计数（而非请求级参数）
                    vo.setLikeCount(getCountFromRedisOrDb(ri.getTargetType(), ri.getTargetId(), InteractionTypeEnum.LIKE.getValue(), 0).total);
                    vo.setFavoriteCount(getCountFromRedisOrDb(ri.getTargetType(), ri.getTargetId(), InteractionTypeEnum.FAVORITE.getValue(), 0).total);
                    // 最近七天的 新增点赞
                    vo.setRecentLikeCount(getCountFromRedisOrDb(ri.getTargetType(), ri.getTargetId(), InteractionTypeEnum.LIKE.getValue(), 7).recent);
                    vo.setRecentFavoriteCount(getCountFromRedisOrDb(ri.getTargetType(), ri.getTargetId(), InteractionTypeEnum.FAVORITE.getValue(), 7).recent);
                    return vo;
                }).toList();

        // 7. 返回响应
        Page<ResourceInteractionStatsVO> voPage = new Page<>(request.getCurrent(), request.getPageSize(), totalCount);
        voPage.setRecords(interactionStatsVOS);
        return voPage;
    }

    // todo 后续再实现 互动趋势、热门资源排行榜、互动记录列表等功能
    // =================== 统计 相关 ========================
    /**
     * 热门资源 Top N 排行榜
     *
     * @param request 统计请求参数
     * @return 热门资源排行榜列表
     */
    @Override
    public List<AdminTopResourceVO> getTopResources(TopResourceRequest request) {
        return List.of();
    }

    /**
     * 互动趋势（按天聚合）
     *
     * @param request 统计请求参数
     * @return 互动趋势列表
     */
    @Override
    public List<AdminRITrendVO> getInteractionTrend(InteractionTrendRequest request) {
        return List.of();
    }

    /**
     * 互动记录列表（含来源信息，排查刷量）
     *
     * @param request 统计请求参数
     * @return 分页的互动记录列表
     */
    @Override
    public Page<AdminInteractionVO> getInteractionList(InteractionQueryRequest request) {
        int current = request.getCurrent();
        int pageSize = request.getPageSize();
        // 1. 构建查询条件并分页查询
        QueryWrapper<ResourceInteraction> wrapper = getQueryWrapper(request);
        wrapper.orderByDesc("createTime");
        Page<ResourceInteraction> page = this.page(new Page<>(current, pageSize), wrapper);

        List<ResourceInteraction> records = page.getRecords();
        if (records.isEmpty()) {
            return new Page<>(current, pageSize, 0);
        }

        // 2. 批量查询用户信息（避免 N+1）
        Set<Long> userIds = records.stream()
                .map(ResourceInteraction::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, User> userMap = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        // 3. 批量查询收藏夹名称（仅 favorite 类型）
        Set<Long> folderIds = records.stream()
                .filter(ri -> InteractionTypeEnum.FAVORITE.getValue().equals(ri.getInteractionType()))
                .map(ResourceInteraction::getFolderId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> folderNameMap = new HashMap<>();
        if (!folderIds.isEmpty()) {
            favoriteFolderService.listByIds(folderIds).forEach(f -> folderNameMap.put(f.getId(), f.getName()));
        }

        // 4. 转 VO
        Page<AdminInteractionVO> voPage = new Page<>(current, pageSize, page.getTotal());
        voPage.setRecords(records.stream().map(ri -> {
            AdminInteractionVO vo = new AdminInteractionVO();
            vo.setId(ri.getId());
            vo.setTargetType(ri.getTargetType());
            vo.setTargetId(ri.getTargetId());
            vo.setInteractionType(ri.getInteractionType());
            vo.setUserId(ri.getUserId());
            vo.setFolderId(ri.getFolderId());
            vo.setSource(ri.getSource());
            vo.setIp(ri.getIp());
            vo.setUserAgent(ri.getUserAgent());
            vo.setCreateTime(ri.getCreateTime());
            // 填充用户信息
            User user = userMap.get(ri.getUserId());
            if (user != null) {
                vo.setUserName(user.getUserName());
                vo.setUserAvatar(user.getUserAvatar());
            }
            // 填充收藏夹名称
            if (ri.getFolderId() != null) {
                vo.setFolderName(folderNameMap.get(ri.getFolderId()));
            }
            return vo;
        }).collect(Collectors.toList()));
        return voPage;
    }
    // ====== 刷新 计数 相关 ======
    @Scheduled(fixedRate = 43200000) // 每 24 小时执行一次
    @Transactional
    @Override
    public void syncInteractionCount() {
//        Map<String, Integer> likeMap = commonCacheManager.drainCounters(CommonCacheManager.CACHE_COMMENT_LIKE_DELTA);
//        Map<String, Integer> favorite = commonCacheManager.drainCounters(CommonCacheManager.CACHE_RESOURCE_FAVORITE_COUNT);

    }

    /**
     * 互动记录查询条件构建（管理端）
     *
     * @param request 互动查询请求参数
     * @return 查询条件
     */
    @Override
    public QueryWrapper<ResourceInteraction> getQueryWrapper(InteractionQueryRequest request) {
        QueryWrapper<ResourceInteraction> queryWrapper = new QueryWrapper<>();
        if (request == null) return queryWrapper;

        Long id = request.getId();
        String interactionType = request.getInteractionType();
        String targetType = request.getTargetType();
        Long targetId = request.getTargetId();
        //Long folderId = request.getFolderId();
        String source = request.getSource();
        String ip = request.getIp();
        Long userId = request.getUserId();
        Date startTime = request.getCreateTime();
        //Date updateTime = request.getUpdateTime();

        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(StrUtil.isNotBlank(interactionType), "interactionType", interactionType);
        queryWrapper.eq(StrUtil.isNotBlank(targetType), "targetType", targetType);
        queryWrapper.eq(ObjectUtil.isNotEmpty(targetId), "targetId", targetId);
        //queryWrapper.eq(ObjectUtil.isNotEmpty(folderId), "folderId", folderId);
        queryWrapper.eq(StrUtil.isNotBlank(source), "source", source);
        queryWrapper.eq(StrUtil.isNotBlank(ip), "ip", ip);
        queryWrapper.eq(ObjectUtil.isNotEmpty(userId), "userId", userId);
        queryWrapper.ge(ObjectUtil.isNotEmpty(startTime), "createTime", startTime);
        //queryWrapper.le(ObjectUtil.isNotEmpty(updateTime), "updateTime", updateTime);

        // 动态排序
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();
        // COMMENT_IN_ALLOWED_SORT_FIELDS 白名单引入，避免 SQL 注入
        // MyBatis-Plus 的 `orderBy` 方法对 `sortField` 不做转义，用户可传入 `id) -- ` 等构造注入语句
        if (StrUtil.isNotBlank(sortField)) {
            ThrowUtils.throwIf(
                    !SortFieldsConstant.COMMENT_IN_ALLOWED_SORT_FIELDS.contains(sortField),
                    ErrorCode.PARAMS_ERROR, "非法排序字段"
            );
            queryWrapper.orderBy(StrUtil.isNotBlank(sortField), "ascend".equals(sortOrder), sortField);
        }
        return queryWrapper;
    }

    // ===== 内部方法 =====

    /**
     * 获取互动记录
     *
     * @param userId     用户ID
     * @param targetType 资源类型
     * @param targetId   资源ID
     * @param type       互动类型
     * @return 返回互动记录，如果不存在则返回null
     */
    private ResourceInteraction getInteraction(Long userId, String targetType,
                                               Long targetId, InteractionTypeEnum type) {
        return this.getOne(new LambdaQueryWrapper<ResourceInteraction>()
                .eq(ResourceInteraction::getUserId, userId)
                .eq(ResourceInteraction::getTargetType, targetType)
                .eq(ResourceInteraction::getTargetId, targetId)
                .eq(ResourceInteraction::getInteractionType, type.getValue()));
    }

    // ── incrementCount / decrementCount 改为 invalidate ──────────
    // 之前的bug：`CACHE_RESOURCE_LIKE_COUNT` 空间同时被快照读（`getCounter`）和计数写（`increment`）使用。INCR 无法知道 key 过期前的真实基数。
    // 逻辑：点赞写入 DB 后，让 Redis 快照失效；
    //   下次读取 getCountFromRedisOrDb 时 Redis miss → 从 DB 重建正确总量
    //   代价：点赞后首次读 count 多一次 DB 查询（SELECT COUNT，极轻量，完全可接受）

    /**
     * Redis 计数递增，key 格式：aiZhiKu:resource:{type}:count:{targetType}:{targetId}
     */
    private void incrementCount(String targetType, Long targetId, String type) {
        String key = targetType + ":" + targetId;
        String cacheName = (InteractionTypeEnum.LIKE.getValue()).equals(type)
                ? CommonCacheManager.CACHE_RESOURCE_LIKE_COUNT
                : CommonCacheManager.CACHE_RESOURCE_FAVORITE_COUNT;
//        commonCacheManager.increment(cacheName, key,
//                INTERACTION_DELTA_TTL.toMinutes(), TimeUnit.MINUTES);
        // 快照失效，下次读取自动从 DB 重建，彻底消除快照与 INCR 的数据错误
        commonCacheManager.invalidate(cacheName, key, CacheLevel.DISTRIBUTED);
    }

    /**
     * Redis 计数递减，key 格式：aiZhiKu:resource:{type}:count:{targetType}:{targetId}
     */
    private void decrementCount(String targetType, Long targetId, String type) {
        String key = targetType + ":" + targetId;
        String cacheName = (InteractionTypeEnum.LIKE.getValue()).equals(type)
                ? CommonCacheManager.CACHE_RESOURCE_LIKE_COUNT
                : CommonCacheManager.CACHE_RESOURCE_FAVORITE_COUNT;
//        commonCacheManager.decrement(cacheName, key,
//                INTERACTION_DELTA_TTL.toMinutes(), TimeUnit.MINUTES);
        commonCacheManager.invalidate(cacheName, key, CacheLevel.DISTRIBUTED);
    }

    /**
     * 删除收藏夹中的资源
     *
     * @param existing 互动记录
     * @return 是否成功
     */
    private boolean deleteInFolder(ResourceInteraction existing) {
        FavoriteFolder favoriteFolder = favoriteFolderService.getById(existing.getFolderId());// 获取收藏夹信息
        ThrowUtils.throwIf(favoriteFolder == null, ErrorCode.NOT_FOUND_ERROR, "收藏夹不存在");
        favoriteFolder.setResourceCount(favoriteFolder.getResourceCount() - 1);
        return favoriteFolderService.updateById(favoriteFolder);
    }

    /**
     * 确保收藏夹存在，如果不存在则创建一个默认收藏夹
     *
     * @param userId   用户ID
     * @param folderId 收藏夹ID
     * @return 收藏夹ID
     */
    private Long ensureFolder(Long userId, Long folderId) {
        // 1. 是否有指定 收藏夹
        if (folderId != null) return folderId; // 如果指定了收藏夹ID，则返回

        // 2. 没有指定收藏夹，则需要查询是否有默认收藏夹
        FavoriteFolder folder = favoriteFolderService.getOne(
                new LambdaQueryWrapper<FavoriteFolder>()
                        .eq(FavoriteFolder::getUserId, userId)
                        .eq(FavoriteFolder::getIsDefault, 1)
        );
        if (folder != null) return folder.getId(); // 如果有默认收藏夹，则返回

        // 3. 没有默认收藏夹，则创建一个收藏夹，并且设置为默认收藏夹
        FavoriteFolder favoriteFolder = new FavoriteFolder();
        favoriteFolder.setUserId(userId);
        favoriteFolder.setName("默认收藏夹");
        favoriteFolder.setDescription("系统自动创建的默认收藏夹");
        favoriteFolder.setIsDefault(1);
        favoriteFolder.setResourceCount(0); // 问题：此时还没有实际收藏，所以设置为 0，需要在收藏时再加 1
        favoriteFolder.setSortOrder(1);
        favoriteFolder.setIsPrivate(1); // 默认收藏夹为 私有
        try {
            favoriteFolderService.save(favoriteFolder);
        } catch (DuplicateKeyException e) {
            // 并发场景：另一个请求已创建，重新查询
            return favoriteFolderService.getOne(
                    new LambdaQueryWrapper<FavoriteFolder>()
                            .eq(FavoriteFolder::getUserId, userId)
                            .eq(FavoriteFolder::getIsDefault, 1)
            ).getId();
        }
        return favoriteFolder.getId();
    }

    /**
     * 从 Redis 读取计数，Redis 无值时回源 DB
     */
    // ── getCountFromRedisOrDb（快照型，直接接入 get()） ─────────
    // 原来：手动 GET → miss → DB → SET，还混用 delta/snapshot 语义
    // 现在：Cache-Aside 语义清晰，门面统一管理
    private CountResult getCountFromRedisOrDb(String targetType, Long targetId, String type, int days) {

        String cacheName = (InteractionTypeEnum.LIKE.getValue()).equals(type)
                ? CommonCacheManager.CACHE_RESOURCE_LIKE_COUNT
                : CommonCacheManager.CACHE_RESOURCE_FAVORITE_COUNT;

        // ── 总量：Redis 优先，miss 才回源 DB ────────────────────
        String totalKey = targetType + ":" + targetId;
        Integer total = commonCacheManager.getCounter(cacheName, totalKey);

        /**
         * 当然还可以直接使用 门面的 get()，put()
         * Integer total = commonCacheManager.get(
         *     cacheName,
         *     totalKey,
         *     () -> Math.toIntExact(this.count(eq)),   // loader：DB 查总量
         *     CacheLevel.DISTRIBUTED,
         *     120   // 2 小时 = 120 分钟
         * );
         */

        if (total == null) {
            // redis 没有缓存，回源 DB
            LambdaQueryWrapper<ResourceInteraction> eq = new LambdaQueryWrapper<ResourceInteraction>()
                    .eq(ResourceInteraction::getTargetType, targetType)
                    .eq(ResourceInteraction::getTargetId, targetId)
                    .eq(ResourceInteraction::getInteractionType, type);
            total = Math.toIntExact(this.count(eq));
            /**
             * commonCacheManager.put(
             *   cacheName,
             *   totalKey,
             *   total,
             *   CacheLevel.DISTRIBUTED,
             *   120
             * )
             */
            commonCacheManager.setCounter(cacheName, totalKey, total, LIKE_COUNT_CACHE_HOURS, TimeUnit.HOURS);
        }

        int recent = 0;
        // 查最近N天
        if (days > 0) {
            String recentKey = targetType + ":" + targetId + ":recent" + days;
            /**
             * Integer cachedRecent = commonCacheManager.get(
             *     cacheName,
             *     recentKey,
             *     () -> Math.toIntExact(this.count(recentEq)),
             *     CacheLevel.DISTRIBUTED,
             *     120
             * );
             */
            Integer cachedRecent = commonCacheManager.getCounter(cacheName, recentKey);
            if (cachedRecent != null) {
                recent = cachedRecent;
            } else {
                Calendar calendar = Calendar.getInstance();
                calendar.add(Calendar.DAY_OF_YEAR, -days);
                Date since = calendar.getTime();
                LambdaQueryWrapper<ResourceInteraction> recentEq = new LambdaQueryWrapper<ResourceInteraction>()
                        .eq(ResourceInteraction::getTargetType, targetType)
                        .eq(ResourceInteraction::getTargetId, targetId)
                        .eq(ResourceInteraction::getInteractionType, type)
                        .ge(ResourceInteraction::getCreateTime, since);
                recent = Math.toIntExact(this.count(recentEq));
                commonCacheManager.setCounter(cacheName, recentKey, recent, LIKE_COUNT_CACHE_HOURS, TimeUnit.HOURS);
            }
        }
        return new CountResult(total, recent);
    }

    /**
     * 计数结果记录类
     * 为了避免 getCountFromRedisOrDb 函数的返回值类型为 List<Integer>，使用一个内部静态类来封装总计数和最近计数
     *
     * @param total
     * @param recent
     */
    private record CountResult(int total, int recent) {
        // 这个 record 类会自动生成构造函数、getter 方法、equals、hashCode 和 toString 方法
        // 所以被调用的时候，可以直接使用 CountResult 对象，而不需要再定义一个内部类
        // 例如：CountResult result = new CountResult(total, recent); 就可以得到 total 和 recent 的值 ==> result.total() 和 result.recent()
    }
}




