package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.dto.space.SpaceAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.space.SpaceQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceLevelEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.space.SpaceVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.SpaceMapper;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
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
    private TransactionTemplate transactionTemplate;// 事务模板，提供编程式事务管理的支持，可以在代码中手动控制事务的开始、提交和回滚

    private static final ConcurrentHashMap<Long, Object> LOCK_MAP = new ConcurrentHashMap<>();
    /**
     * 创建空间
     *
     * @param spaceAddRequest 创建空间请求
     * @param loginUser       当前登录用户
     * @return 创建的空间ID
     */
    @Override
    public long addSpace(SpaceAddRequest spaceAddRequest, User loginUser) {
        // 1. 填充默认参数
        Space space = new Space();
        BeanUtils.copyProperties(spaceAddRequest, space);
        if (StrUtil.isBlank(space.getSpaceName())) {
            space.setSpaceName("未命名空间");
        }
        if (space.getSpaceLevel() == null) {
            space.setSpaceLevel(SpaceLevelEnum.COMMON.getValue());
        }
        this.fillSpaceBySpaceLevel(space);

        // 2. 校验参数
        validSpace(space, true);

        // 3. 校验权限，非管理员只能创建普通空间
        Long userId = loginUser.getId();
        space.setUserId(userId);

        if (space.getSpaceLevel() != SpaceLevelEnum.COMMON.getValue() && !userService.isAdmin(loginUser)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "空间创建权限错误，只能创建普通版空间");
        }

        Object lock = LOCK_MAP.computeIfAbsent(userId, k -> new Object());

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
//        Integer spaceType = spaceQueryRequest.getSpaceType();
        String sortField = spaceQueryRequest.getSortField();
        String sortOrder = spaceQueryRequest.getSortOrder();

        // 创建查询条件
        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjectUtil.isNotEmpty(userId), "userId", userId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(spaceLevel), "spaceLevel", spaceLevel);
//        queryWrapper.eq(ObjectUtil.isNotEmpty(spaceType), "spaceType", spaceType);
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

        SpaceLevelEnum spaceLevelEnum = SpaceLevelEnum.getEnumByValue(spaceLevel);// 得到空间等级枚举
        // 验证空间等级是否合法
        if (add) {
            // 新增
            ThrowUtils.throwIf(spaceName == null, ErrorCode.PARAMS_ERROR, "空间名称不能为空");
            ThrowUtils.throwIf(spaceLevel == null, ErrorCode.PARAMS_ERROR, "空间等级不能为空");
        }
        // 更新
        // 如果要修改空间级别
        if (spaceLevel != null && spaceLevelEnum == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "空间级别不存在");
        }

        if (StrUtil.isNotBlank(spaceName) && spaceName.length() > 20) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "空间名称过长");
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
}




