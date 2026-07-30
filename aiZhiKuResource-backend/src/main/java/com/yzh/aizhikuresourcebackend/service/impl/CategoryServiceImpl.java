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
import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.domain.dto.category.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Category;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.category.CategoryUserVO;
import com.yzh.aizhikuresourcebackend.domain.vo.category.CategoryVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.CategoryMapper;
import com.yzh.aizhikuresourcebackend.service.CategoryService;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager.CacheLevel;

import java.util.*;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【category(资源分类表)】的数据库操作Service实现
 * @createDate 2026-06-21 18:51:39
 */
@Service
@Slf4j
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, Category> implements CategoryService {

    @Resource
    private UserService userService;

    @Resource
    private PictureService pictureService;

    @Resource
    private CommonCacheManager commonCacheManager;

    /**
     * 用户端分类树缓存过期时间（分钟）
     */
    private static final long CATEGORY_TREE_EXPIRE_MINUTES = 30;

    /**
     * 获取分类树 -- 管理端（含禁用分类）
     *
     * @return 分类树
     */
    @Override
    public List<CategoryVO> listCategoryTreeForAdmin() {
        LambdaQueryWrapper<Category> wrapper = new LambdaQueryWrapper<Category>()
                .orderByDesc(Category::getSortOrder) //降序，保证前端展示时 sortOrder 大的在前，sortOrder 小的在后
                .orderByAsc(Category::getId);        //升序，保证父分类在前，子分类在后，方便构建树结构

        List<Category> categoryList = this.list(wrapper);
        return buildTree(categoryList, 0L);
    }
    // 用户端 — 只查启用，精简字段

    /**
     * 获取分类树 -- 只查启用，精简字段
     * 用户端只展示启用的分类，所以 status = 1
     *
     * @return 分类树
     */
    @Override
    public List<CategoryUserVO> listCategoryTreeForUser() {

        // 通过 门面模式 来获取缓存的分类树，如果缓存不存在，则从数据库查询并构建树形结构，然后缓存起来
        return commonCacheManager.get(
                CommonCacheManager.CACHE_CATEGORY_USER_TREE,
                "all",
                () -> {
                    List<Category> all = this.list(new LambdaQueryWrapper<Category>()
                            .eq(Category::getStatus, 1)
                            .orderByDesc(Category::getSortOrder)
                            .orderByAsc(Category::getId));
                    return buildUserTree(all, 0L);
                },
                CacheLevel.LOCAL,
                CATEGORY_TREE_EXPIRE_MINUTES
        );
    }

    /**
     * 构建树形结构 -- 管理端
     */
    private List<CategoryVO> buildTree(List<Category> categoryList, Long parentId) {
        // 避免 N + 1
        // 获取所有创建者 id，去重，这样做是为了一次性获取用户信息，避免在循环中多次查询数据库
        Set<Long> creatorIdSet = categoryList.stream()
                .map(Category::getCreatorId)
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toSet());

        // 获取所有创建者信息（空集合时 listByIds 会产生非法 SQL，需提前判断）
        Map<Long, User> creatorMap = creatorIdSet.isEmpty()
                ? new HashMap<>()
                : userService.listByIds(creatorIdSet)
                        .stream()
                        .collect(Collectors.toMap(User::getId, u -> u));

        return buildTree(categoryList, parentId, creatorMap);
    }

    /**
     * 构建树形结构 -- 管理端（递归，复用已查询的 creatorMap，避免重复查库）
     */
    private List<CategoryVO> buildTree(List<Category> categoryList, Long parentId, Map<Long, User> creatorMap) {
        return categoryList.stream()
                .filter(c -> parentId.equals(c.getParentId()))
                .map(
                        c ->
                        {
                            Long creatorId = c.getCreatorId();
                            CategoryVO vo = CategoryVO.objToVo(c);
                            if (creatorId != null && creatorId > 0) {
                                User user = creatorMap.get(creatorId);
                                if (user != null) {
                                    vo.setUser(userService.getUserVO(user));
                                }
                            }
                            vo.setChildren(buildTree(categoryList, c.getId(), creatorMap));
                            return vo;
                        })
                .collect(Collectors.toList());
    }

    /**
     * 构建树形结构 -- 用户端
     */
    private List<CategoryUserVO> buildUserTree(List<Category> categoryList, Long parentId) {
        return categoryList.stream()
                .filter(c -> parentId.equals(c.getParentId()))
                .map(
                        c ->
                        {
                            CategoryUserVO vo = CategoryUserVO.objToVo(c);
                            vo.setChildren(buildUserTree(categoryList, c.getId()));
                            return vo;
                        })
                .collect(Collectors.toList());
    }

    /**
     * 添加分类
     *
     * @param request   分类信息
     * @param loginUser 登录用户
     * @return 分类信息
     */
    @Override
    @Transactional
    public Category addCategory(CategoryAddRequest request, User loginUser) {
        // 1. 校验参数
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        String name = request.getName();
        Long parentId = request.getParentId();
        // 校验同级不重名，同级分类下 name 唯一
        checkDuplicateName(name, parentId, null);

        Category category = new Category();
        BeanUtils.copyProperties(request, category);

        // 2. 判断当前分类层级
        // 是父分类还是子分类，父分类的 parentId = 0 或 null，子分类的 parentId = 父分类 id
        // 如果是子分类，校验父分类是否存在
        Category parent = null;
        if (parentId == null || parentId == 0) {
            category.setParentId(0L);
            category.setLevel(1);
        } else {
            parent = this.getById(parentId);
            if (parent == null) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "父分类不存在");
            }
            category.setLevel(parent.getLevel() + 1);
            ThrowUtils.throwIf(category.getLevel() > 3, ErrorCode.PARAMS_ERROR, "最多支持三级分类");
        }

        // 3. 填充数据
        category.setCreatorId(loginUser.getId()); // 创建者 id = 管理员 // todo 因为团队空间也可以自定义自己的分类，所以这里不直接写死为管理员 id，而是登录用户 id
        category.setResourceCount(0);
        category.setStatus(1);  // 新增分类默认启用

        // 操作数据库
        boolean result = this.save(category);
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "添加分类失败");

        // 4. 修改 path 字段，path = 父分类 path + 父分类 id + ","
        // 所以需要先插入 获得 id 后再更新 path 字段
        String path = buildPath(category, parent);
        category.setPath(path);

        // 5. 完善更新，操作数据库
        result = this.updateById(category);
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "更新分类路径失败");

        log.info("新增分类成功: id={}, name={}, parentId={}", category.getId(), name, parentId);

        // 6. 缓存失效，清除用户端分类树缓存
        evictUserTreeCache();
        return category;
    }

    /**
     * 更新分类
     *
     * @param request   分类信息
     * @param loginUser 登录用户
     */
    @Override
    @Transactional
    public void updateCategory(CategoryUpdateRequest request, User loginUser) {
        ThrowUtils.throwIf(request == null || request.getId() == null, ErrorCode.PARAMS_ERROR);
        Long id = request.getId();
        String categoryName = request.getName();
        Category category = this.getById(id);
        if (category == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "分类不存在");
        }
        // 如果改了名称，校验同级不重名
        if (ObjUtil.notEqual(categoryName, category.getName())) {
            checkDuplicateName(categoryName, category.getParentId(), id);
        }

        // 只更新允许修改的字段，不覆盖 creatorId
        category.setName(request.getName());
        category.setIcon(request.getIcon());
        category.setCoverImage(request.getCoverImage());
        category.setDescription(request.getDescription());
        if (request.getSortOrder() != null) {
            category.setSortOrder(request.getSortOrder());
        }
        boolean update = updateById(category);
        ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新分类失败");

        // 缓存失效，清除用户端分类树缓存
        evictUserTreeCache();
    }

    /**
     * 删除分类
     *
     * @param request   分类删除请求
     * @param loginUser 登录用户
     */
    @Override
    @Transactional
    public void deleteCategory(CategoryDeleteRequest request, User loginUser) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long categoryId = request.getId();
        Category category = this.getById(categoryId);
        if (category == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "分类不存在");
        }

        // 检查是否有子分类
        long childCount = count(
                new LambdaQueryWrapper<Category>()
                        .eq(Category::getParentId, categoryId)
        );
        if (childCount > 0) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "请先删除子分类");
        }

        long pictureCount = pictureService.count(
                new LambdaQueryWrapper<Picture>().eq(Picture::getCategoryId, categoryId)
        );

        ThrowUtils.throwIf(pictureCount > 0, ErrorCode.OPERATION_ERROR,
                "该分类下还有 " + pictureCount + " 张图片，请先移除后再删除");
        boolean remove = this.removeById(categoryId);
//        // todo 后续分类关联了资源，可以把它们的分类设置为 null，或者设置为默认分类，等等，具体看业务需求怎么设计
        // todo 到时候就可以通过中间表，来级联将对应的 图片的分类设置为 null
//        pictureService.update(new LambdaUpdateWrapper<Picture>()
//                .eq(Picture::getCategoryId, categoryId)
//                .set(Picture::getCategoryId, null));

        ThrowUtils.throwIf(!remove, ErrorCode.OPERATION_ERROR, "删除分类失败");



        log.info("删除分类: id={}, name={}", categoryId, category.getName());

        // 缓存失效，清除用户端分类树缓存
        evictUserTreeCache();
    }

    /**
     * 获取分类详情
     *
     * @param categoryId 分类id
     * @return 分类信息
     */
    @Override
    public CategoryVO getCategoryDetail(Long categoryId) {
        ThrowUtils.throwIf(categoryId == null, ErrorCode.PARAMS_ERROR);
        Category category = this.getById(categoryId);
        if (category == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "分类不存在");
        }
        return getCategoryVO(category);
    }

    /**
     * 批量启停用分类
     *
     *  // 更新 --->  停用/启用父分类时，未级联处理子分类 --> 解决
     */
    @Override
    @Transactional
    public void batchUpdateStatus(List<Long> ids, Integer status) {
        ThrowUtils.throwIf(CollUtil.isEmpty(ids), ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(status == null || (status != 0 && status != 1), ErrorCode.PARAMS_ERROR);
        List<Category> categories = this.listByIds(ids);
        categories.forEach(
                c -> c.setStatus(status)
        );
        boolean batchUpdate = this.updateBatchById(categories);
        ThrowUtils.throwIf(!batchUpdate, ErrorCode.OPERATION_ERROR, "批量更新分类状态失败");
        log.info("批量更新分类状态: ids={}, status={}", ids, status);

        // 缓存失效，清除用户端分类树缓存
        evictUserTreeCache();
    }

    /**
     * 更新分类状态
     *
     * @param request 更新状态请求
     *
     * // 更新 --->  停用/启用父分类时，未级联处理子分类  ---> 解决
     */
    @Override
    @Transactional
    public void updateStatus(CategoryStatusRequest request) {
        // 参数校验
        Long id = request.getId();
        Integer status = request.getStatus();
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(status == null || (status != 0 && status != 1), ErrorCode.PARAMS_ERROR);

        // 获取分类信息
        Category category = this.getById(id);
        ThrowUtils.throwIf(category == null, ErrorCode.NOT_FOUND_ERROR, "分类不存在");

        // ========== 优化：停用/启用父分类时，级联处理子分类 ==========
        // 获取所有子分类（包括自己），然后批量更新它们的状态
        // 通过 path 字段来查询所有子分类，path 包含了父分类的 id，所以可以通过 like 来查询出所有子分类
        if (status == 0) {// 停用，级联停用所有子层
            String categoryPath = category.getPath();// 得到当前分类的 path
            if (StrUtil.isNotBlank(categoryPath)) {
                LambdaUpdateWrapper<Category> updateWrapper = new LambdaUpdateWrapper<Category>()
                        .likeRight(Category::getPath, categoryPath) // path LIKE '/1/5/%' path 以 categoryPath 开头的分类都是当前分类的子分类（包括自己）
                        .ne(Category::getId, id) // 排除自己
                        .set(Category::getStatus, status);
                this.update(updateWrapper); // 叶子节点无子分类时 0 行受影响，属正常情况
                log.info("停用分类及其子分类: id={}, status={}", id, status);
            }
        }

        // 更新当前分类状态
        category.setStatus(status);
        boolean update = this.updateById(category);

        ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新分类状态失败");
        log.info("更新分类状态: id={}, status={}", id, status);

        // 缓存失效，清除用户端分类树缓存
        evictUserTreeCache();
    }

    /**
     * 获取分类列表封装的方法，可以为原有的分类关联创建用户的信息
     *
     * @param CategoryPage 分类分页信息
     * @param adminId      管理员id (因为目前需求分类都是管理员创建的，所以这里暂时直接传管理员id，后续如果团队空间也可以自定义分类了，再优化这里的关联逻辑)
     * @return 分类列表
     */
    @Override
    public Page<CategoryVO> getCategoryVOPage(Page<Category> CategoryPage, Long adminId) {
        // 定义返回值
        Page<CategoryVO> CategoryVOPage = new Page<>(CategoryPage.getCurrent(), CategoryPage.getSize(), CategoryPage.getTotal());
        // 获取列表信息
        List<Category> CategoryList = CategoryPage.getRecords();// 获取当前页的数据
        // 如果列表为空，直接返回
        if (CollUtil.isEmpty(CategoryList)) {
            return CategoryVOPage;
        }
        // 分类列表CategoryList不为空
        List<CategoryVO> CategoryVOList = CategoryList
                .stream()
                .map(CategoryVO::objToVo)
                .toList(); // stream 流 + lambda表达式

        // 优化
        // 先获取userId集合（去重）
        Set<Long> userIdSet = CategoryList.stream()
                .map(Category::getCreatorId)
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toSet());
        // 根据userId集合查询用户信息，得到一个Map，key是userId，value是User对象
        Map<Long, List<User>> map = userService.listByIds(userIdSet)
                .stream()
                .collect(Collectors.groupingBy(User::getId, Collectors.toList()));

        // 然后根据这个Map来完成返回值的写入 即写入 userVO
        CategoryVOList.forEach(
                CategoryVO -> {
                    Long userId = CategoryVO.getCreatorId();
                    User user = null;
                    if (map.containsKey(userId)) {
                        List<User> users = map.get(userId);// 得到user列表（其实就是1个）
                        user = users.get(0);
                    }
                    CategoryVO.setUser(userService.getUserVO(user));
                }
        );

//        /**
//         * //todo 由于目前 分类 都是管理员创建的，所以这里暂时只关联管理员的信息，后续如果团队空间也可以自定义分类了，再优化这里的关联逻辑
//         */
//        UserVO adminVO = userService.getUserVO(userService.getById(adminId));
//        CategoryVOList.forEach(
//                CategoryVO -> {
//                    CategoryVO.setUser(adminVO);
//                }
//        );
        CategoryVOPage.setRecords(CategoryVOList);
        return CategoryVOPage;
    }

    /**
     * 获取查询条件
     *
     * @param request 查询条件
     * @return 查询条件
     */
    @Override
    public QueryWrapper<Category> getQueryWrapper(CategoryQueryRequest request) {
        QueryWrapper<Category> queryWrapper = new QueryWrapper<>();
        if (request == null) return queryWrapper;

        // 添加查询条件
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getId()), "id", request.getId());
        queryWrapper.like(StrUtil.isNotBlank(request.getName()), "name", request.getName());
        queryWrapper.like(StrUtil.isNotBlank(request.getDescription()), "description", request.getDescription());
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getParentId()), "parentId", request.getParentId());
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getCreatorId()), "creatorId", request.getCreatorId());
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getLevel()), "level", request.getLevel());
        queryWrapper.eq(ObjectUtil.isNotEmpty(request.getStatus()), "status", request.getStatus());

        // 时间范围
        queryWrapper.ge(ObjUtil.isNotEmpty(request.getStartEditTime()), "updateTime", request.getStartEditTime());
        queryWrapper.lt(ObjUtil.isNotEmpty(request.getEndEditTime()), "updateTime", request.getEndEditTime());

        // searchText，模糊搜索，同时支持name、description
        String searchText = request.getSearchText();
        if (StrUtil.isNotBlank(searchText)) {
            queryWrapper.and(
                    wrapper -> wrapper.like("name", searchText)
                            .or()
                            .like("description", searchText)
            );
        }

        // 动态排序（借鉴 Category 的排序模式）
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();
        queryWrapper.orderBy(StrUtil.isNotBlank(sortField),
                "ascend".equals(sortOrder), sortField);

        return queryWrapper;
    }

    /**
     * 获取分类 VO，关联创建者信息
     *
     * @param category 分类实体
     * @return 分类 VO（含创建者信息）
     */
    @Override
    public CategoryVO getCategoryVO(Category category) {
        ThrowUtils.throwIf(category == null, ErrorCode.PARAMS_ERROR);
        CategoryVO categoryVO = CategoryVO.objToVo(category);
        // 关联创建者信息
        Long creatorId = category.getCreatorId();
        if (creatorId != null && creatorId > 0) {
            User creator = userService.getById(creatorId);
            if (creator != null) {
                categoryVO.setUser(userService.getUserVO(creator));
            }
        }
        return categoryVO;
    }


    /**
     * 构建分类路径
     *
     * @param category 分类实体
     * @param parent   父分类（可传 null，内部会自动查询）
     */

    /**
     * 清除用户端分类树缓存
     * 分类数据变更（增删改、启停用）时调用
     */
    private void evictUserTreeCache() {
        commonCacheManager.invalidate(CommonCacheManager.CACHE_CATEGORY_USER_TREE, "all", CacheLevel.LOCAL);
    }

    /**
     * 构建分类路径
     * path = 父分类 path + 父分类 id + "/"
     * 如果是父分类，path = "/" + categoryId + "/"
     * @param category 分类实体
     * @param parent   父分类（内部会自动查询）
     * @return 分类路径
     */
    private String buildPath(Category category, Category parent) {
        Long parentId = category.getParentId();
        Long categoryId = category.getId();
        if (parentId == null || parentId == 0) {
            return "/" + categoryId + "/";
        }
        if (parent == null) {
            parent = getById(parentId);
        }
        return parent.getPath() + categoryId + "/";
    }

    /**
     * 校验同级分类不重名
     */
    private void checkDuplicateName(String name, Long parentId, Long excludeId) {
        LambdaQueryWrapper<Category> wrapper = new LambdaQueryWrapper<Category>()
                .eq(Category::getName, name)
                .eq(Category::getParentId, parentId != null ? parentId : 0);
        if (excludeId != null) {
            wrapper.ne(Category::getId, excludeId);// 排除当前分类id
        }
        if (this.baseMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "同级分类下已存在相同名称");
        }
    }

    /**
     * 定时同步分类下的资源数量
     * 每小时执行一次，批量更新减少 DB 交互
     */
    @Scheduled(fixedRate = 3600000)
    @DistributedScheduledLock(key = "category:syncResourceCount", leaseSeconds = 600)
    @Override
    @Transactional
    public void syncResourceCount() {
        List<Category> categories = this.list();
        List<Category> toUpdate = new ArrayList<>();
        // 构建查询条件
//        QueryWrapper<Picture> queryWrapper = new QueryWrapper<>();
//        queryWrapper.select("categoryId");// 只查询分类id字段，减少数据传输
//        List<Object> pictureCategoryList = pictureService.getBaseMapper().selectObjs(queryWrapper);// 只查询 categoryId 列，返回 List<Object>，每个元素是一个 categoryId
        // todo 这里其实在后面是不是还要看审核状态，或者其他状态字段，来决定哪些资源才算是有效资源，才统计到分类的资源数量里
        // todo 暂时只看 picture 表，后续再扩展 到 video、document 等其他资源表，统计它们的数量加起来才是分类的资源数量
        // 使用 stream + lambda 语法，统计每个分类的资源数量，减少 DB 交互
//        Map<Long, Long> categoryResourceCountMap = pictureCategoryList
//                .stream()
//                .filter(Objects::nonNull)
//                .collect(Collectors.groupingBy(
//                        obj -> Long.parseLong(obj.toString()),
//                        Collectors.counting())
//                );// 得到一个 Map，key 是 categoryId，value 是该分类的资源数量

        // ================= 优化方式 2：使用 SQL 聚合查询 ======================
        // 构建查询条件，查询每个分类下的资源数量，返回一个 List<Map<String, Object>>，每个 Map 对象表示一个分类，包含 categoryId 和 total 两个字段
        // GROUP BY 把聚合下推到了数据库 这样就是减少了内存占用，查询速度更快
        QueryWrapper<Picture> wrapper = new QueryWrapper<Picture>()
                .select("categoryId, count(*) as total")
                .isNotNull("categoryId")
                .groupBy("categoryId");
        List<Map<String, Object>> result = pictureService.getBaseMapper().selectMaps(wrapper);
        Map<Long, Long> categoryResourceCountMap = result.stream()
                .collect(Collectors.toMap(
                        row -> Long.parseLong(row.get("categoryId").toString()),
                        row -> Long.parseLong(row.get("total").toString())
                ));
        categories.forEach(category -> {
            Long resourceCount = categoryResourceCountMap.getOrDefault(category.getId(), 0L);
            if (resourceCount != category.getResourceCount().longValue()) {
                toUpdate.add(category);
                category.setResourceCount(resourceCount.intValue());
            }
        });
        if (CollUtil.isNotEmpty(toUpdate)) {
            boolean b = this.updateBatchById(toUpdate);
            if (!b) {
                log.error("同步分类资源数量: 更新失败");
            }
            log.info("同步分类资源数量: 更新了 {} 个分类", toUpdate.size());
        }
    }
}




