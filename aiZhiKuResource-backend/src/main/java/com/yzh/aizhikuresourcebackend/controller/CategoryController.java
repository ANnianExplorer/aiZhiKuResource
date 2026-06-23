package com.yzh.aizhikuresourcebackend.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.category.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Category;
import com.yzh.aizhikuresourcebackend.domain.vo.category.CategoryUserVO;
import com.yzh.aizhikuresourcebackend.domain.vo.category.CategoryVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.CategoryService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 资源分类控制器
 *
 * @author yzh
 * @since 2026/6/21
 **/
@RestController
@RequestMapping("/category")
public class CategoryController {

    @Resource
    private CategoryService categoryService;

    @Resource
    private UserService userService;

    /**
     * 添加分类
     */
    @PostMapping("/add")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<CategoryVO> addCategory(@RequestBody CategoryAddRequest request){
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        Category category = categoryService.addCategory(request, userService.getById(userId));
        return ResultUtils.success(categoryService.getCategoryVO(category));
    }

    /**
     * 删除分类
     */
    @PostMapping("/delete")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> deleteCategory(@RequestBody CategoryDeleteRequest request){
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        categoryService.deleteCategory(request, userService.getById(userId));
        return ResultUtils.success(true);

    }

    /**
     * 修改分类
     */
    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateCategory(@RequestBody CategoryUpdateRequest request){
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        categoryService.updateCategory(request, userService.getById(userId));
        return ResultUtils.success(true);
    }

    /**
     * 获取单个 分类
     */
    @PostMapping("/get/{id}")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<CategoryVO> getCategoryDetail(@PathVariable Long id){
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMS_ERROR);
        CategoryVO category = categoryService.getCategoryDetail(id);
        return ResultUtils.success(category);
    }

    /**
     * 获取 分类树 管理员
     */
    @GetMapping("/list/tree")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<CategoryVO>> listCategoryTree(){
        List<CategoryVO> categoryTree = categoryService.listCategoryTreeForAdmin();
        return ResultUtils.success(categoryTree);
    }

    /**
     * 获取 分类列表 用户
     */
    @GetMapping("/list/user")
    public BaseResponse<List<CategoryUserVO>> listCategoryForUser(){
        List<CategoryUserVO> categoryUserVOList = categoryService.listCategoryTreeForUser();
        return ResultUtils.success(categoryUserVOList);
    }

    /**
     * 获取分页
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<CategoryVO>> listCategoryPage(@RequestBody CategoryQueryRequest queryRequest){
        ThrowUtils.throwIf(queryRequest == null, ErrorCode.PARAMS_ERROR);
        // 构建分页对象
        int current = queryRequest.getCurrent();
        int pageSize = queryRequest.getPageSize();
        // 构建查询条件
        Page<Category> categoryPage = categoryService.page(
                new Page<>(current, pageSize),
                categoryService.getQueryWrapper(queryRequest)
        );
        return ResultUtils.success(categoryService.getCategoryVOPage(categoryPage, UserContext.getUserId()));
    }

    /**
     * 停启用 分类
     */
    @PostMapping("/update/status")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateCategoryStatus(@RequestBody CategoryStatusRequest request){
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        categoryService.updateStatus(request);
        return ResultUtils.success(true);
    }

    /**
     * 批量启停用 分类
     */
    @PostMapping("/update/status/batch")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateCategoryStatusBatch(@RequestBody CategoryBatchStatusRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        categoryService.batchUpdateStatus(request.getIds(), request.getStatus());
        return ResultUtils.success(true);
    }

    /**
     * 查询 分类 状态 ---> 为了给前端展示分类信息
     */
    @GetMapping("/get/status")
    public BaseResponse<Integer> getCategoryStatus(@RequestParam Long id) {
        ThrowUtils.throwIf(id == null, ErrorCode.PARAMS_ERROR);
        Category category = categoryService.getById(id);
        ThrowUtils.throwIf(category == null, ErrorCode.NOT_FOUND_ERROR);
        return ResultUtils.success(category.getStatus());
    }

    /**
     * 手动刷新所有分类的资源数量
     */
    @PostMapping("/sync/resourceCount")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> syncResourceCount() {
        categoryService.syncResourceCount();
        return ResultUtils.success(true);
    }
}
