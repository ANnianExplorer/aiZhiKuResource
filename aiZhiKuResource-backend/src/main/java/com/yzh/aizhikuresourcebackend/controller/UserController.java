package com.yzh.aizhikuresourcebackend.controller;

import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.domain.dto.user.*;
import com.yzh.aizhikuresourcebackend.domain.dto.user.userUpdate.UserOnlyUpdateRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.user.userUpdate.UserPasswordEditRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.user.userUpdate.UserUpdateWrapperRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserLoginVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.BeanUtils;
import org.springframework.web.bind.annotation.*;

/**
 * @author 杨振华
 * @since 2026/4/11
 **/
@RestController
@RequestMapping("/user")
public class UserController {

    @Resource
    // @Autowired 也可以，但是 @Resource 更加推荐，因为 @Autowired 会有注入顺序的问题，@Resource 默认按照名称注入，如果名称相同，则按照类型注入。
    // @Resource 默认安装名称进行注入，而 @Autowired 默认按照类型进行注入，如果有多个同类型的 Bean，则需要配合 @Qualifier 注解指定 Bean 的名称。
    private UserService userService;

    /**
     * 用户注册接口
     */
    @PostMapping("/register")
    // @RequestBody 表示接收的是 JSON 数据，如果不加 @RequestBody，则表示接收的是表单数据
    public BaseResponse<Long> userRegister(@RequestBody UserRegisterRequest userRegisterRequest) {
        ThrowUtils.throwIf(userRegisterRequest == null, ErrorCode.PARAMS_ERROR);
        Long userRegister = userService.userRegister(userRegisterRequest);
        return ResultUtils.success(userRegister);
    }

     /**
     * 用户登录接口
     */
     @PostMapping("/login")
     // @RequestParam 表示接收的是表单数据，如果不加 @RequestParam，则表示接收的是 JSON 数据
     public BaseResponse<UserLoginVO> userLogin(@RequestBody UserLoginRequest userLoginRequest, HttpServletRequest request) {
         ThrowUtils.throwIf(userLoginRequest == null, ErrorCode.PARAMS_ERROR);
         String userAccount = userLoginRequest.getUserAccount();
         String userPassword = userLoginRequest.getUserPassword();
         UserLoginVO user = userService.userLogin(userAccount, userPassword, request);
         return ResultUtils.success(user);
     }

     /**
     * 获取当前登录用户
     */
     @GetMapping("/get/currentUser")
     public BaseResponse<UserLoginVO> getCurrentUser(HttpServletRequest request) {
         User currentUser = userService.getCurrentUser(request);
         UserLoginVO user = userService.getUserLoginVO(currentUser);
         return ResultUtils.success(user);
     }

     /**
     * 用户注销接口
     */
     @PostMapping("/logout")
     public BaseResponse<Boolean> userLogout(HttpServletRequest request) {
         return ResultUtils.success(userService.userLogout(request));
     }

     /**
     * 更新用户信息接口
     */
     @PostMapping("/update")
     public BaseResponse<User> updateByUser(@RequestBody UserUpdateWrapperRequest wRequest, HttpServletRequest request) {
         UserPasswordEditRequest editRequest = wRequest.getEditRequest();
         UserOnlyUpdateRequest updateRequest = wRequest.getUpdateRequest();
         ThrowUtils.throwIf(updateRequest == null, ErrorCode.PARAMS_ERROR);
         // 1. 要先判断当前用户是否登录
         User user = userService.getCurrentUser(request);
         ThrowUtils.throwIf(user == null, ErrorCode.NOT_LOGIN_ERROR);
         // 2. 登录用户可以编辑自己的信息
         // 但必须是自己才能编辑自己的信息
         ThrowUtils.throwIf(!user.getId().equals(updateRequest.getId()), ErrorCode.OPERATION_ERROR, "只能编辑自己的信息");
         BeanUtils.copyProperties(updateRequest, user);
         // 3. 修改密码
         if (editRequest != null) {
             ThrowUtils.throwIf(editRequest.getOldPassword() == null || editRequest.getNewPassword() == null, ErrorCode.PARAMS_ERROR, "密码不能为空");
             ThrowUtils.throwIf(!user.getUserPassword().equals(userService.getEncryptPassword(editRequest.getOldPassword())), ErrorCode.PARAMS_ERROR, "旧密码错误");
             ThrowUtils.throwIf(!editRequest.getNewPassword().equals(editRequest.getCheckPassword()), ErrorCode.PARAMS_ERROR, "新密码与确认密码不相同");
             user.setUserPassword(userService.getEncryptPassword(editRequest.getNewPassword()));
         }

         boolean update = userService.updateById(user);
         ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新失败");

         return ResultUtils.success(user);
     }
}
