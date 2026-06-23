package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.category.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Category;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.category.CategoryUserVO;
import com.yzh.aizhikuresourcebackend.domain.vo.category.CategoryVO;

import java.util.List;

/**
 * @author yzh
 * @description 针对表【category(资源分类表)】的数据库操作Service
 * @createDate 2026-06-21 18:51:40
 */
public interface CategoryService extends IService<Category> {

    /**
     * 获取分类树
     * 管理端
     * @return 分类树列表
     */
    List<CategoryVO> listCategoryTreeForAdmin();

    /**
     * 获取分类树
     * 用户端
     * @return 分类树列表
     */
    List<CategoryUserVO> listCategoryTreeForUser();

    /**
     * 添加分类
     *
     * @param request 分类添加请求参数
     * @return 分类
     */
    Category addCategory(CategoryAddRequest request, User loginUser);

    /**
     * 修改分类
     *
     * @param request 分类更新请求参数
     */
    void updateCategory(CategoryUpdateRequest request, User loginUser);

    /**
     * 删除分类
     *
     * @param request 分类删除请求参数
     * @param loginUser 登录用户
     */
    void deleteCategory(CategoryDeleteRequest request, User loginUser);

    /**
     * 获取分类详情
     *
     * @param categoryId 分类id
     * @return 分类详情
     */
    CategoryVO getCategoryDetail(Long categoryId);

    /**
     * 修改分类状态
     *
     * @param request 分类状态请求参数
     */
    void updateStatus(CategoryStatusRequest request);

    /**
     * 获取分类VO
     * @param categoryPage 分类分页对象
     * @param adminId 管理员id
     * @return 分类VO分页对象
     */
    Page<CategoryVO> getCategoryVOPage(Page<Category> categoryPage, Long adminId);

    /**
     * 根据查询条件构建查询条件
     *
     * @param request 查询条件
     * @return 查询条件
     */
    QueryWrapper<Category> getQueryWrapper(CategoryQueryRequest request);

    /**
     * 获取分类VO
     *
     * @param category 分类
     * @return 分类VO
     */
    CategoryVO getCategoryVO(Category category);

    /**
     * 批量启停用分类
     * @param ids 分类id列表
     * @param status 分类状态
     */
    void batchUpdateStatus(List<Long> ids, Integer status);

    /**
     * 同步资源数量
     */
    void syncResourceCount();
}
