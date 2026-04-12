package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.user.UserRegisterRequest;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserLoginVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.mapper.UserMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

/**
* @author yzh
* @description 针对表【user(用户)】的数据库操作Service实现
* @createDate 2026-04-12 14:21:04
*/
@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {


    /**
     * 用户注册
     *
     * @param userRegisterRequest 用户注册请求
     * @return 注册用户id
     */
    @Override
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
        String encryptPassword = getEncryptPassword(userRegisterRequest.getUserPassword());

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
        newUser.setUserAvatar("https://gd-hbimg.huaban.com/e3ab67337a862db06e50623994beff0c9bc7541d24c4-K4MjFf_fw658");
        newUser.setUserProfile("这个人很懒，什么都没有留下~");
        boolean save = this.save(newUser);
        ThrowUtils.throwIf(!save, ErrorCode.SYSTEM_ERROR, "用户注册失败");

        // 为什么可以拿到userId？因为MyBatis-Plus在插入数据时会自动将生成的主键回填到实体对象中，
        // 所以在调用save方法后，newUser对象的id属性就已经被赋值了。
        return newUser.getId();
    }

    /**
     * 用户登录
     *
     * @param userAccount  用户账号
     * @param userPassword 用户密码
     * @return 登录用户
     */
    @Override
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
        return this.getUserLoginVO(user);
    }

    /**
     * 获取当前用户
     * @param request 请求对象
     * @return 当前用户
     */
    @Override
    public User getCurrentUser(HttpServletRequest request) {
        // 1. 先判断是否登录，也就是说session中是否有用户信息
        Object userObj = request.getSession().getAttribute(UserConstant.USER_LOGIN_STATE);
        User user = (User) userObj;
        ThrowUtils.throwIf(ObjUtil.isNull(user) || user.getId() == null, ErrorCode.NOT_LOGIN_ERROR, "用户未登录，请登录后重试");
        // 2. 获取用户信息
        User currentUser = this.getById(user.getId());
        ThrowUtils.throwIf(ObjUtil.isNull(currentUser), ErrorCode.OPERATION_ERROR, "该用户不存在！");

        return currentUser;
    }

    /**
     * 用户退出登录
     * @param request 请求对象
     * @return 退出登录结果
     */
    @Override
    public Boolean userLogout(HttpServletRequest request) {
        // 1. 判断是否登录
        Object userObj = request.getSession().getAttribute(UserConstant.USER_LOGIN_STATE);
        ThrowUtils.throwIf(ObjUtil.isNull(userObj), ErrorCode.OPERATION_ERROR, "用户未登录");
        // 2. 退出登录，也就是清除session中的用户信息
        request.getSession().removeAttribute(UserConstant.USER_LOGIN_STATE);
        return true;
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
     * 获取加密后的密码
     */
    @Override
    public String getEncryptPassword(String password) {
        // 抽象出来，因为其他的模块可能会用到，比如登录，修改密码，更新用户信息等等
        // 可以加盐，也可以使用更安全的加密算法，这里为了简单起见，直接使用MD5加密
        String slat = "yzh"; // 盐值，应该放在配置文件中，不能硬编码在代码中
        return DigestUtils.md5DigestAsHex((slat + password).getBytes());
    }
}




