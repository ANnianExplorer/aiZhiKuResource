package com.yzh.aizhikuresourcebackend.controller.admin;

import com.yzh.aizhikuresourcebackend.service.LoginService;

import cn.hutool.core.util.ObjUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.DeleteRequest;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.user.UserAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.user.UserQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.user.UserUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanUtils;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 管理用户接口
 *
 * @author yzh
 * @since 2026/4/12
 **/
@RestController
@RequestMapping("/admin/user")
public class AdminUserController {
    @Resource
    private UserService userService;

    @Resource
    private LoginService loginService;

    /**
     * 添加用户
     *
     * @param userAddRequest 添加用户请求
     * @return 添加结果
     */
    @PostMapping("/add")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Long> addUser(@RequestBody UserAddRequest userAddRequest) {
        ThrowUtils.throwIf(ObjUtil.isEmpty(userAddRequest), ErrorCode.PARAMS_ERROR);
        User user = new User();
        BeanUtils.copyProperties(userAddRequest, user);
        String encryptPassword = userService.getEncryptPassword("123456");
        user.setUserPassword(encryptPassword);
        user.setUserAvatar(UserConstant.DEFAULT_USER_AVATAR);
        user.setUserProfile("这个人很懒，什么都没有留下~");
        boolean save = userService.save(user);
        ThrowUtils.throwIf(!save, ErrorCode.SYSTEM_ERROR, "添加用户失败");
        return ResultUtils.success(user.getId());
    }

    /**
     * 根据 id 获取用户（仅管理员）
     */
    @GetMapping("/get")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<User> getUserById(@RequestParam Long id) {
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
        User user = userService.getById(id);
        ThrowUtils.throwIf(user == null, ErrorCode.NOT_FOUND_ERROR);
        return ResultUtils.success(user);
    }

    /**
     * 根据 id 获取包装类
     */
    @GetMapping("/get/vo")
    public BaseResponse<UserVO> getUserVoById(@RequestParam Long id) {
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
        User user = userService.getById(id);
        ThrowUtils.throwIf(user == null, ErrorCode.NOT_FOUND_ERROR);
        return ResultUtils.success(userService.getUserVO(user));
    }

    /**
     * 删除用户
     */
    @PostMapping("/delete")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> deleteUser(@RequestBody DeleteRequest deleteRequest) {
        if (deleteRequest == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        boolean b = userService.removeById(deleteRequest.getId());
        return ResultUtils.success(b);
    }

    /**
     * 更新用户（若变更角色则 CAS 递增 tokenVersion 并清理全端会话，确保降权/封禁零延迟生效）
     */
    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateUser(@RequestBody UserUpdateRequest userUpdateRequest) {
        if (userUpdateRequest == null || userUpdateRequest.getId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User user = new User();
        BeanUtils.copyProperties(userUpdateRequest, user);
        User previous = userService.getById(user.getId());
        ThrowUtils.throwIf(previous == null, ErrorCode.NOT_FOUND_ERROR);
        boolean roleChanged = user.getUserRole() != null && !user.getUserRole().equals(previous.getUserRole());
        var update = userService.lambdaUpdate().eq(User::getId, previous.getId());
        if (user.getUserRole() != null) {
            // CAS 校验旧角色，避免并发修改角色互相覆盖
            update.eq(User::getUserRole, previous.getUserRole());
        }
        if (roleChanged) {
            // 角色变化时原子递增 tokenVersion，使目标用户旧 AT 立即失效
            update.setSql("tokenVersion = COALESCE(tokenVersion, 0) + 1");
        }
        user.setId(null);
        boolean result = update.update(user);
        if (result && roleChanged) {
            // 同步回收目标用户的 Redis RT 与 Sa-Token SPACE 会话
            loginService.clearSessions(previous.getId());
        }
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR);
        return ResultUtils.success(true);
    }

    /**
     * 获取用户列表（仅管理员）分页
     * @param queryRequest 查询参数
     * @return 用户列表
     */
    @PostMapping("/list/page/vo")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<UserVO>> listUserVOByPage(@RequestBody UserQueryRequest queryRequest) {
        // 1. 校验参数
        ThrowUtils.throwIf(queryRequest == null, ErrorCode.PARAMS_ERROR);
        // 2. 分页查询
        // 2.1 得到分页参数
        long current = queryRequest.getCurrent();
        long pageSize = queryRequest.getPageSize();
        // 2.2 创建分页条件
        Page<User> page = userService.page(new Page<>(current, pageSize), userService.getQueryWrapper(queryRequest));

        Page<UserVO> userVOPage = new Page<>(current, pageSize, page.getTotal());
        List<UserVO> userVOList = userService.getUserVOList(page.getRecords());
        userVOPage.setRecords(userVOList);
        return ResultUtils.success(userVOPage);
    }

}
