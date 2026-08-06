package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.config.auth.UserContextDTO;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.user.UserQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.user.UserRegisterRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserLoginVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.StpKit;
import com.yzh.aizhikuresourcebackend.mapper.UserMapper;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.util.DigestUtils;

import java.util.ArrayList;
import java.util.List;

/**
* @author yzh
* @description 针对表【user(用户)】的数据库操作Service实现
* @createDate 2026-04-12 14:21:04
*/
@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    @Resource
    @Lazy
    private SpaceService spaceService;

    /**
     * 用户注册
     *
     * @param userRegisterRequest 用户注册请求
     * @return 注册用户id
     */
    @Override
    @Transactional(rollbackFor = Exception.class) // 注册用户时，创建默认私人空间也需要事务管理
    public long userRegister(UserRegisterRequest userRegisterRequest) {
        // 用户注册逻辑
        // 1. 校验用户注册请求参数是否合法
        if (StrUtil.hasBlank(userRegisterRequest.getUserAccount(), userRegisterRequest.getUserPassword(), userRegisterRequest.getCheckPassword())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户注册请求不能为空");
        }
        ThrowUtils.throwIf(userRegisterRequest.getUserAccount().length() < 4, ErrorCode.PARAMS_ERROR, "用户账号不能小于四位");
        ThrowUtils.throwIf(userRegisterRequest.getUserPassword().length() < 6, ErrorCode.PARAMS_ERROR, "用户账号不能小于六位");
        ThrowUtils.throwIf(!userRegisterRequest.getUserPassword().equals(userRegisterRequest.getCheckPassword()), ErrorCode.PARAMS_ERROR, "两次输入的密码不一致");

        // 2. 校验账号是否重复
        LambdaQueryWrapper<User> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(User::getUserAccount, userRegisterRequest.getUserAccount());
        User user = this.getOne(queryWrapper);
        ThrowUtils.throwIf(ObjUtil.isNotNull(user), ErrorCode.OPERATION_ERROR, "用户账号重复");

        // 3. 密码处理
        // 可以加盐，也可以使用更安全的加密算法，这里为了简单起见，直接使用MD5加密
        // 抽象出来，因为其他的模块可能会用到，比如登录，修改密码，更新用户信息等等
        //    旧代码：String encryptPassword = getEncryptPassword(userRegisterRequest.getUserPassword());
        //    新代码：
        String encryptPassword = BCrypt.hashpw(userRegisterRequest.getUserPassword(), BCrypt.gensalt());

        // 4. 插入数据库
        User newUser = new User();
        /*newUser.builder()
                .userAccount(userRegisterRequest.getUserAccount())
                .userPassword(encryptPassword)
                .build();*/
        newUser.setUserAccount(userRegisterRequest.getUserAccount());
        newUser.setUserPassword(encryptPassword);
        newUser.setUserRole(UserEnums.USER.getValue());
        newUser.setUserName("用户" + userRegisterRequest.getUserAccount());
        newUser.setUserAvatar(UserConstant.DEFAULT_USER_AVATAR);
        newUser.setUserProfile("这个人很懒，什么都没有留下~");
        boolean save = this.save(newUser);
        ThrowUtils.throwIf(!save, ErrorCode.SYSTEM_ERROR, "用户注册失败");

        // 为什么可以拿到userId？因为MyBatis-Plus在插入数据时会自动将生成的主键回填到实体对象中，
        // 所以在调用save方法后，newUser对象的id属性就已经被赋值了。
        Long userId = newUser.getId();
        try {
            spaceService.createDefaultPrivateSpace(newUser);
        } catch (Exception e) {
            // 不能只吞异常：标记回滚并重抛，否则默认空间失败 → 用户也回滚（避免半成品态）
            log.error("默认空间创建失败，回滚注册: userId={}", userId, e);
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "注册后初始化空间失败，请重试");
        }
        return userId;
    }

    /**
     * 用户登录
     *
     * @param userAccount  用户账号
     * @param userPassword 用户密码
     * @return 登录用户
     */
    @Override
    @Deprecated // 该方法已废弃，统一登录入口请使用 LoginService.login(String loginType, LoginRequest request)
    public UserLoginVO userLogin(String userAccount, String userPassword, HttpServletRequest request) {
        // 1. 校验参数
        ThrowUtils.throwIf(StrUtil.hasBlank(userAccount, userPassword), ErrorCode.PARAMS_ERROR, "账号或密码不能为空");
        // 2. 封装密码
        ThrowUtils.throwIf(userPassword.length() < 6, ErrorCode.PARAMS_ERROR, "密码不能小于六位");
        String encryptPassword = getEncryptPassword(userPassword);
        // 3. 查询用户
        LambdaQueryWrapper<User> queryWrapper = new LambdaQueryWrapper<User>()
                .eq(User::getUserAccount, userAccount)
                .eq(User::getUserPassword, encryptPassword);
        User user = this.getOne(queryWrapper);
        ThrowUtils.throwIf(ObjUtil.isNull(user), ErrorCode.OPERATION_ERROR, "用户名或密码错误，请再次登录");
        // 4. 登录成功，返回用户信息
        request.getSession().setAttribute(UserConstant.USER_LOGIN_STATE, user);

        // 记录用户登录态到 Sa-token，便于空间鉴权时使用，注意保证该用户信息与 SpringSession 中的信息过期时间一致
        StpKit.SPACE.login(user.getId());
        StpKit.SPACE.getSession().set(UserConstant.USER_LOGIN_STATE, user);
        return this.getUserLoginVO(user);
    }

    /**
     * 获取当前用户
     * @param request 请求对象
     * @return 当前用户
     */
    @Override
    public User getCurrentUser(HttpServletRequest request) {

        // ---------------------
        User currentUser;
        // 适应 jwt 登录方案，改为从统一的 UserContext 中获取当前用户
        UserContextDTO ctx = UserContext.getOrNull();
        if (ctx != null) {
            currentUser = this.getById(ctx.getUserId());
            ThrowUtils.throwIf(ObjUtil.isNull(currentUser), ErrorCode.OPERATION_ERROR, "该用户不存在！");
            return currentUser;
        }
        // ---------------------
        // session 方案兜底

        // 1. 先判断是否登录，也就是说session中是否有用户信息
        Object userObj = request.getSession().getAttribute(UserConstant.USER_LOGIN_STATE);
        User user = (User) userObj;
        ThrowUtils.throwIf(ObjUtil.isNull(user) || user.getId() == null, ErrorCode.NOT_LOGIN_ERROR, "用户未登录，请登录后重试");
        // 2. 获取用户信息
        currentUser = this.getById(user.getId());
        ThrowUtils.throwIf(ObjUtil.isNull(currentUser), ErrorCode.OPERATION_ERROR, "该用户不存在！");

        return currentUser;
    }

    /**
     * 用户退出登录
     * @param request 请求对象
     * @return 退出登录结果
     */
    @Override
    @Deprecated // 该方法已废弃，统一登出入口请使用 LoginService.logout(Long userId)
    public Boolean userLogout(HttpServletRequest request) {
        // 1. 判断是否登录
        Object userObj = request.getSession().getAttribute(UserConstant.USER_LOGIN_STATE);
        ThrowUtils.throwIf(ObjUtil.isNull(userObj), ErrorCode.OPERATION_ERROR, "用户未登录");
        // 2. 退出登录，也就是清除session中的用户信息
        request.getSession().removeAttribute(UserConstant.USER_LOGIN_STATE);
        return true;
    }

    /**
     * 判断是否为管理员
     *
     * @param user 用户对象
     * @return 是否为管理员
     */
    @Override
    public boolean isAdmin(User user) {
        if (user == null) {
            return false;
        }
        return UserEnums.ADMIN.getValue().equals(user.getUserRole());
    }

    /**
     * 将User对象转换为UserLoginVO对象
     * @param user User对象
     * @return UserLoginVO对象
     */
    @Override
    public UserLoginVO getUserLoginVO(User user) {
        UserLoginVO userLoginVO = new UserLoginVO();
        BeanUtils.copyProperties(user, userLoginVO);
        return userLoginVO;
    }

    /**
     * 将User对象转换为UserVO对象
     * @param user User对象
     * @return UserVO对象
     */
    @Override
    public UserVO getUserVO(User user) {
        UserVO userVO = new UserVO();
        BeanUtils.copyProperties(user, userVO);
        return userVO;
    }

    /**
     * 将User对象列表转换为UserVO对象列表
     * @param userList User对象列表
     * @return UserVO对象列表
     */
    @Override
    public List<UserVO> getUserVOList(List<User> userList) {
        if (CollUtil.isEmpty(userList)) {
            return new ArrayList<>();
        }
        return userList.stream()
                // 使用的是stream流，将User对象转换为UserVO对象，lambda表达式中调用了getUserVO方法，
                // 将User对象转换为UserVO对象，最后将转换后的UserVO对象收集到一个List中返回。
                .map(this::getUserVO).toList();
    }

    /**
     * 获取加密后的密码
     */
    @Override
    public String getEncryptPassword(String password) {
        // 抽象出来，因为其他的模块可能会用到，比如登录，修改密码，更新用户信息等等
        // 可以加盐，也可以使用更安全的加密算法，这里为了简单起见，直接使用MD5加密
        String slat = "yzh"; // 盐值，应该放在配置文件中，不能硬编码在代码中
        return DigestUtils.md5DigestAsHex((slat + password).getBytes());
    }

    /**
     * tokenVersion 原子自增（改密码 / 退出所有设备 / 封禁时调用）
     *
     * 使用 Mapper 原子 UPDATE 而非 getById + set + updateById，
     * 避免并发场景下的竞态条件（两线程同时读到旧版本号各自 +1 只生效一次）。
     */
    @Override
    public void incrementTokenVersion(Long userId) {
        int rows = baseMapper.incrementTokenVersion(userId);
        if (rows == 0) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "用户不存在，tokenVersion 更新失败");
        }
    }

    /**
     * 检查账号是否存在
     * @param userId 用户id
     * @param userAccount 用户账号
     * @return 是否存在
     */
    @Override
    public boolean checkAccountExist(Long userId, String userAccount) {
        return this.count(new LambdaQueryWrapper<User>()
                .eq(User::getUserAccount, userAccount)
                .ne(ObjUtil.isNotNull(userId), User::getId, userId)) > 0;
    }

    /**
     * 根据用户查询请求构建查询条件
     * @param userQueryRequest 用户查询请求
     * @return 查询条件
     */
    @Override
    public QueryWrapper<User> getQueryWrapper(UserQueryRequest userQueryRequest) {
        if (userQueryRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请求参数为空");
        }
        Long id = userQueryRequest.getId();
        String userAccount = userQueryRequest.getUserAccount();
        String userName = userQueryRequest.getUserName();
        String userProfile = userQueryRequest.getUserProfile();
        String userRole = userQueryRequest.getUserRole();
        String sortField = userQueryRequest.getSortField();
        String sortOrder = userQueryRequest.getSortOrder();
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq(ObjUtil.isNotNull(id), "id", id);
        queryWrapper.eq(StrUtil.isNotBlank(userRole), "userRole", userRole);
        queryWrapper.like(StrUtil.isNotBlank(userAccount), "userAccount", userAccount);
        queryWrapper.like(StrUtil.isNotBlank(userName), "userName", userName);
        queryWrapper.like(StrUtil.isNotBlank(userProfile), "userProfile", userProfile);
        queryWrapper.orderBy(StrUtil.isNotEmpty(sortField), sortOrder.equals("ascend"), sortField);
        return queryWrapper;
    }
}




