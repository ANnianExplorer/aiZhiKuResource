package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.yzh.aizhikuresourcebackend.domain.dto.space.SpaceAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.space.SpaceQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.SpaceUser;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceLevelEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceRoleEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.space.SpaceVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.SpaceMapper;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.SpaceUserService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【space(空间)】的数据库操作Service实现
 * @createDate 2026-04-22 16:55:02
 */
@Service
public class SpaceServiceImpl extends ServiceImpl<SpaceMapper, Space> implements SpaceService {

    @Resource
    private UserService userService;

    @Resource
    private SpaceUserService spaceUserService;

//    @Resource
//    @Lazy
//    private DynamicShardingManager dynamicShardingManager;

    @Resource
    private TransactionTemplate transactionTemplate;// 事务模板，提供编程式事务管理的支持，可以在代码中手动控制事务的开始、提交和回滚

    private static final ConcurrentHashMap<Long, Object> LOCK_MAP = new ConcurrentHashMap<>();

    // todo 后续整合进入门面层
    private final Cache<String, String> LOCAL_CACHE =
            Caffeine.newBuilder().initialCapacity(1024)
                    .maximumSize(10000L)
                    // 缓存 5 分钟移除
                    .expireAfterWrite(5L, TimeUnit.MINUTES)
                    .build();
    /**
     * 创建空间
     *
     * @param spaceAddRequest 创建空间请求
     * @param loginUser       当前登录用户
     * @return 创建的空间ID
     */
    @Override
    public long addSpace(SpaceAddRequest spaceAddRequest, User loginUser) {
        // 1. 默认值
        if (StrUtil.isBlank(spaceAddRequest.getSpaceName())) {
            spaceAddRequest.setSpaceName("未命名空间");
        }
        if (spaceAddRequest.getSpaceLevel() == null) {
            spaceAddRequest.setSpaceLevel(SpaceLevelEnum.COMMON.getValue());
        }
        if (spaceAddRequest.getSpaceType() == null) {
            spaceAddRequest.setSpaceType(SpaceTypeEnum.PRIVATE.getValue());
        }
        // 在此处将实体类和 DTO 进行转换
        Space space = new Space();
        BeanUtils.copyProperties(spaceAddRequest, space);
        // 2. 填充数据
        this.fillSpaceBySpaceLevel(space);

        // 3. 校验权限，非管理员只能创建普通空间
        Long userId = loginUser.getId();
        space.setUserId(userId);

        if (space.getSpaceLevel() != SpaceLevelEnum.COMMON.getValue() && !userService.isAdmin(loginUser)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "空间创建权限错误，只能创建普通版空间");
        }

        // 使用的是LOCK_MAP.computeIfAbsent方法来获取锁对象，这个方法会根据用户ID生成一个唯一的锁对象，并且保证在多线程环境下不会有重复的锁对象被创建。这样就可以确保同一个用户在同一时间只能创建一个空间，避免重复创建空间的问题。
        // 使用ConcurrentHashMap的好处是它是线程安全的，可以在多线程环境下安全地进行读写操作，而不需要额外的同步机制。这使得我们可以高效地管理用户ID和锁对象之间的映射关系，确保在高并发情况下也能正确地控制空间创建的流程。
        Object lock = LOCK_MAP.computeIfAbsent(userId, k -> new Object());

        /**
         * 使用 ConcurrentHashMap 做用户级锁管理【保证容器并发安全】
         * 通过 synchronized 保证同一用户请求串行执行【保证业务并发安全】
         * 再结合 TransactionTemplate 保证数据库操作原子性【保证数据一致性】
         * 从而实现单体低并发场景下的业务并发安全。
         */
        synchronized (lock) {
            // 事务控制，保证在判断和创建空间的过程中不会有其他线程插入数据，导致重复创建空间
            Long newSpaceId = transactionTemplate.execute(status -> {
                if (!userService.isAdmin(loginUser)) {
                    // 判断是否已经有了空间
                    // “属于该用户且空间类型匹配”的记录是否存在
                    /******************************
                     * 如果你已经有了一个“私有空间”，你仍然可以创建一个“团队空间”。
                     * 但如果你已经有了一个“私有空间”，你就不能再创建第二个“私有空间”了。
                     *******************************/
                    boolean exists = this.lambdaQuery()
                            .eq(Space::getUserId, userId)
                            .eq(Space::getSpaceType, spaceAddRequest.getSpaceType())
                            .exists();
                    // 已有空间
                    if (exists) {
                        throw new BusinessException(ErrorCode.OPERATION_ERROR, "用户已经创建过空间");
                    }
                }
                // 创建空间
                boolean save = this.save(space);
                ThrowUtils.throwIf(!save, ErrorCode.OPERATION_ERROR, "空间创建失败");

                // 如果是团队空间，关联新增团队成员记录
                if (SpaceTypeEnum.TEAM.getValue() == spaceAddRequest.getSpaceType()) {
                    SpaceUser spaceUser = new SpaceUser();
                    spaceUser.setSpaceId(space.getId());
                    spaceUser.setUserId(userId);
                    spaceUser.setSpaceRole(SpaceRoleEnum.ADMIN.getValue());
                    boolean result = spaceUserService.save(spaceUser);
                    ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "创建团队成员记录失败");
                }

                // 创建分表
                //dynamicShardingManager.createSpacePictureTable(space);

                return space.getId();
            });
            return Optional.ofNullable(newSpaceId).orElse(-1L);
        }

                // 4. 控制同一个用户只能创建一个私有空间
        /*String lock = String.valueOf(userId).intern();
        // 锁住用户id，保证同一个用户在同一时间只能创建一个空间，避免重复创建空间
        synchronized (lock) {
            // 事务控制，保证在判断和创建空间的过程中不会有其他线程插入数据，导致重复创建空间
            Long newSpaceId = transactionTemplate.execute(status -> {
                // 判断是否已经有了空间
                boolean exists = this.lambdaQuery()
                        .eq(Space::getUserId, userId)
                        .exists();
                // 已有空间
                if (exists) {
                    throw new BusinessException(ErrorCode.OPERATION_ERROR, "用户已经创建过空间");
                }
                // 创建空间
                boolean save = this.save(space);
                ThrowUtils.throwIf(!save, ErrorCode.OPERATION_ERROR, "空间创建失败");
                return space.getId();
            });
            return Optional.ofNullable(newSpaceId).orElse(-1L);
        }
*/
    }

    /**
     * 获取空间封装的方法，可以为原有的空间关联创建用户的信息
     *
     * @param space   空间
     * @param request 请求
     * @return 空间信息
     */
    @Override
    public SpaceVO getSpaceVO(Space space, HttpServletRequest request) {
        // 对象转封装类
        SpaceVO spaceVO = SpaceVO.objToVo(space);
        // 获取创建用户信息
        Long userId = space.getUserId();
        if (userId != null) {
            User user = userService.getById(userId);
            UserVO userVO = userService.getUserVO(user);
            spaceVO.setUser(userVO);
        }
        return spaceVO;
    }

    /**
     * 获取空间列表封装的方法，可以为原有的空间关联创建用户的信息
     *
     * @param spacePage 空间分页信息
     * @param request   请求
     * @return 空间列表
     */
    @Override
    public Page<SpaceVO> getSpaceVOPage(Page<Space> spacePage, HttpServletRequest request) {
        // 定义返回值
        Page<SpaceVO> spaceVOPage = new Page<>(spacePage.getCurrent(), spacePage.getSize(), spacePage.getTotal());
        // 获取列表信息
        List<Space> spaceList = spacePage.getRecords();// 获取当前页的数据
        // 如果列表为空，直接返回
        if (CollUtil.isEmpty(spaceList)) {
            return spaceVOPage;
        }
        // 拿到spaceVOList
        List<SpaceVO> spaceVOList = spaceList.stream()
                .map(SpaceVO::objToVo)
                .filter(ObjectUtil::isNotEmpty)
                .toList();

        // 拿到用户id列表（去重），这样做是为了一次性获取用户信息，避免在循环中多次查询数据库
        Set<Long> userIdSet = spaceList.stream()
                .map(Space::getUserId)
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toSet());

        // 获取用户信息Map，key是用户id，value是用户信息集合
        Map<Long, List<User>> map = userService.listByIds(userIdSet)
                .stream()
                .collect(Collectors.groupingBy(User::getId, Collectors.toList()));

        // 根据map中获取用户信息，并设置到spaceVO中
        spaceVOList.forEach(spaceVO -> {
            Long userId = spaceVO.getUserId();
            User user = null;
            if (map.containsKey(userId)) {
                user = map.get(userId).get(0);
            }
            spaceVO.setUser(userService.getUserVO(user));
        });
        spaceVOPage.setRecords(spaceVOList);

        return spaceVOPage;
    }

    /**
     * 根据查询条件构建查询条件
     *
     * @param spaceQueryRequest 查询条件
     * @return 查询条件
     */
    @Override
    public QueryWrapper<Space> getQueryWrapper(SpaceQueryRequest spaceQueryRequest) {
        QueryWrapper<Space> queryWrapper = new QueryWrapper<>();
        if (spaceQueryRequest == null) {
            return queryWrapper;
        }
        // 从对象中取值
        Long id = spaceQueryRequest.getId();
        Long userId = spaceQueryRequest.getUserId();
        String spaceName = spaceQueryRequest.getSpaceName();
        Integer spaceLevel = spaceQueryRequest.getSpaceLevel();
        Integer spaceType = spaceQueryRequest.getSpaceType();
        String sortField = spaceQueryRequest.getSortField();
        String sortOrder = spaceQueryRequest.getSortOrder();


        // 创建查询条件
        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjectUtil.isNotEmpty(userId), "userId", userId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(spaceLevel), "spaceLevel", spaceLevel);
        queryWrapper.eq(ObjectUtil.isNotEmpty(spaceType), "spaceType", spaceType);
        queryWrapper.like(StrUtil.isNotBlank(spaceName), "spaceName", spaceName);

        // 排序
        // 如果 sortField 不为空，就按 sortField 排序；如果 sortOrder 是 "ascend" 就升序，否则降序。
        queryWrapper.orderBy(StrUtil.isNotBlank(sortField), "ascend".equals(sortOrder), sortField);

        return queryWrapper;
    }

    /**
     * 校验空间信息
     *
     * @param space 待校验的空间信息
     * @param add   是否为创建操作
     */
    @Override
    public void validSpace(Space space, boolean add) {
        ThrowUtils.throwIf(space == null, ErrorCode.PARAMS_ERROR);
        String spaceName = space.getSpaceName();
        Integer spaceLevel = space.getSpaceLevel();

        // 新增团队空间校验
        Integer spaceType = space.getSpaceType();
        SpaceTypeEnum spaceTypeEnum = SpaceTypeEnum.getEnumByValue(spaceType);

        SpaceLevelEnum spaceLevelEnum = SpaceLevelEnum.getEnumByValue(spaceLevel);// 得到空间等级枚举
        // 验证空间等级是否合法
        if (add) {
            // 新增
            ThrowUtils.throwIf(spaceName == null, ErrorCode.PARAMS_ERROR, "空间名称不能为空");
            ThrowUtils.throwIf(spaceLevel == null, ErrorCode.PARAMS_ERROR, "空间等级不能为空");
            ThrowUtils.throwIf(spaceType == null, ErrorCode.PARAMS_ERROR, "空间类型不能为空");
        }
        // 更新
        // 如果要修改空间级别
        if (spaceLevel != null && spaceLevelEnum == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "空间级别不存在");
        }

        if (StrUtil.isNotBlank(spaceName) && spaceName.length() > 20) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "空间名称过长");
        }
        if (spaceType != null && spaceTypeEnum == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "空间类型不存在");
        }
    }

    /**
     * 根据空间等级填充空间信息
     * 空间本身的限额是空，才会做限额填充
     *
     * @param space 待填充的空间信息
     */
    @Override
    public void fillSpaceBySpaceLevel(Space space) {
        // 根据空间等级填充空间信息
        Integer spaceLevel = space.getSpaceLevel();
        SpaceLevelEnum spaceLevelEnum = SpaceLevelEnum.getEnumByValue(spaceLevel);
        if (spaceLevelEnum != null) {
            long maxSize = spaceLevelEnum.getMaxSize();
            if (space.getMaxSize() == null) {
                space.setMaxSize(maxSize);
            }
            long maxCount = spaceLevelEnum.getMaxCount();
            if (space.getMaxCount() == null) {
                space.setMaxCount(maxCount);
            }
        }
    }

    /**
     * 校验用户对空间权限
     *
     * @param loginUser 当前登录用户
     * @param space     待校验的空间
     */
    @Override
    public void checkSpaceAuth(User loginUser, Space space) {
        // 判断用户是否是空间创建者，或者用户是否是管理员
        if (!space.getUserId().equals(loginUser.getId()) && !userService.isAdmin(loginUser)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
    }

    /**
     * 判断用户是否是空间成员
     *
     * @param spaceId 空间id
     * @param userId  用户id
     * @return 是否是空间成员
     */
    @Override
    public boolean isSpaceMember(Long spaceId, Long userId) {
        if (spaceId == null || userId == null) return false;
        // Caffeine 缓存空间成员映射（key=spaceId:userId, ttl=5min）
        String res = LOCAL_CACHE.get(spaceId + ":" + userId, k -> {
            SpaceUser su = spaceUserService.getOne(new LambdaQueryWrapper<SpaceUser>()
                    .eq(SpaceUser::getSpaceId, spaceId)
                    .eq(SpaceUser::getUserId, userId));
            return JSONUtil.toJsonStr(su);
        });
        return res != null;
    }

    /**
     * 更新空间已使用大小
     * 容量约束必须和累加更新在同一条 SQL 里完成，不能拆成"先查后写"两步。
     * 三类资源 统一改造为调用 `updateSpaceUsedSize`，并处理返回 `false`（容量不足）的情况。
     *
     * @param spaceId  空间id
     * @param deltaBytes 增加的字节数
     * @param deltaCount 增加的资源数量
     * @return 是否更新成功
     */
    @Override
    public boolean updateSpaceUsedSize(Long spaceId, long deltaBytes, int deltaCount) {
        if (spaceId == null) return true;
        return this.lambdaUpdate()
                .eq(Space::getId, spaceId)
                // 避免竞态时序（同一空间容量剩余 10MB，两个并发请求各上传 8MB 文件），预检和落库之间没有任何互斥手段，会造成 TOCTOU（Time-Of-Check to Time-Of-Use）竞态。
                .apply("totalSize + {0} <= maxSize", deltaBytes)   // 容量约束
                .setSql("totalSize = totalSize + " + deltaBytes)
                .setSql("totalCount = totalCount + " + deltaCount)
                .update();
    }

    /**
     * 获取用户的默认私有空间id
     *
     * @param userId 用户id
     * @return 默认私有空间id
     */
    @Override
    public Long findDefaultPrivateSpaceId(Long userId) {
        ThrowUtils.throwIf(userId == null, ErrorCode.PARAMS_ERROR, "用户id不能为空");
        User user = userService.getById(userId);// 校验用户是否存在
        ThrowUtils.throwIf(user == null, ErrorCode.PARAMS_ERROR, "用户不存在");
        return this.lambdaQuery()
                .eq(Space::getUserId, userId)
                .eq(Space::getSpaceType, SpaceTypeEnum.PRIVATE.getValue())
                .oneOpt()
                .map(Space::getId)
                .orElse(null);
    }

    /**
     * 创建用户的默认私有空间
     *
     * @param user 用户
     * @return 默认私有空间id
     */
    @Override
    public Long createDefaultPrivateSpace(User user) {
        Long existingId = findDefaultPrivateSpaceId(user.getId());
        if (existingId != null) return existingId;

        SpaceAddRequest req = new SpaceAddRequest();
        req.setSpaceName("#" + user.getUserName() + "# 的个人资源库空间");
        req.setSpaceLevel(SpaceLevelEnum.COMMON.getValue());
        req.setSpaceType(SpaceTypeEnum.PRIVATE.getValue());
        return addSpace(req, user);   // 复用现有 addSpace（含 lock、事务、空间等级填充）
    }
}




