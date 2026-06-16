package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yzh.aizhikuresourcebackend.domain.dto.user.UserQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.user.UserRegisterRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserLoginVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
* @author yzh
* @description 针对表【user(用户)】的数据库操作Service
* @createDate 2026-04-12 14:21:04
*/
public interface UserService extends IService<User> {
    /**
     * 用户注册
     *
     * @param userRegisterRequest 用户注册请求
     * @return 注册用户id
     */
    long userRegister(UserRegisterRequest userRegisterRequest);

    /**
     * 用户登录
     *
     * @param userAccount  用户账号
     * @param userPassword 用户密码
     * @return 登录用户
     */
    @Deprecated
    UserLoginVO userLogin(String userAccount, String userPassword, HttpServletRequest  request);

    /**
     * 获取当前登录用户
     *
     * @param request 请求
     * @return 当前登录用户
     */
    User getCurrentUser(HttpServletRequest request);

    /**
     * 用户注销
     *
     * @param request 请求
     * @return 是否注销成功
     */
    @Deprecated
    Boolean userLogout(HttpServletRequest request);


    /**
     * 是否为管理员
     *
     * @param user 用户
     * @return 是否为管理员
     */
    boolean isAdmin(User user);

    /**
     * 将User对象转换为UserLoginVO对象
     * @param user User对象
     * @return UserLoginVO对象
     */
    UserLoginVO getUserLoginVO(User user);

    /**
     * 将User对象转换为UserVO对象
     * @param user User对象
     * @return UserVO对象
     */
    UserVO getUserVO(User user);

    /**
     * 将User列表转换为UserVO列表
     * @param userList User列表
     * @return UserVO列表
     */
    List<UserVO> getUserVOList(List<User> userList);

    /**
     * 获取加密后的密码
     */
    String getEncryptPassword(String password);


    /**
     * tokenVersion 自增
     * @param userId 用户id
     */
    void incrementTokenVersion(Long userId);

    /**
     * 检查账号是否存在
     * @param userId 用户id
     * @param userAccount 账号
     * @return 是否存在
     */
    boolean checkAccountExist(Long userId, String userAccount);

    QueryWrapper<User> getQueryWrapper(UserQueryRequest userQueryRequest);
}
