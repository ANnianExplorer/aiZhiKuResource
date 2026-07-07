package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.space.SpaceAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.space.SpaceQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.space.SpaceVO;
import jakarta.servlet.http.HttpServletRequest;

/**
 * @author yzh
 * @description 针对表【space(空间)】的数据库操作Service
 * @createDate 2026-04-22 16:55:02
 */
public interface SpaceService extends IService<Space> {

    /**
     * 创建空间
     *
     * @param spaceAddRequest 创建空间请求
     * @param loginUser       当前登录用户
     * @return 创建的空间ID
     */
    long addSpace(SpaceAddRequest spaceAddRequest, User loginUser);

    /**
     * 获取空间封装的方法，可以为原有的空间关联创建用户信息
     *
     * @param space   空间
     * @param request 请求
     * @return 空间信息
     */
    SpaceVO getSpaceVO(Space space, HttpServletRequest request);

    /**
     * 获取空间列表封装的方法，可以为原有的空间关联创建用户信息
     *
     * @param spacePage 空间分页信息
     * @param request   请求
     * @return 空间列表
     */
    Page<SpaceVO> getSpaceVOPage(Page<Space> spacePage, HttpServletRequest request);

    /**
     * 根据查询条件构建查询条件
     *
     * @param spaceQueryRequest 查询条件
     * @return 查询条件
     */
    QueryWrapper<Space> getQueryWrapper(SpaceQueryRequest spaceQueryRequest);

    /**
     * 校验空间信息
     *
     * @param space 空间信息
     * @param add   是否为添加操作
     */
    void validSpace(Space space, boolean add);

    /**
     * 根据空间级别填充空间信息
     *
     * @param space 空间信息
     */
    void fillSpaceBySpaceLevel(Space space);

    /**
     * 校验用户对空间权限
     *
     * @param loginUser 当前登录用户
     * @param space     待校验的空间
     */
    void checkSpaceAuth(User loginUser, Space space);


    /**
     * 判断用户是否为空间成员（用于查询场景，不抛异常）
     * 内部：checkSpaceAuth 会抛异常；本方法 catch 后返回 false
     */
    boolean isSpaceMember(Long spaceId, Long userId);

    /**
     * 空间容量增量更新（正数=增加，负数=归还）
     * 用 setSql 做原子累加，避免并发写覆盖
     * @return 是否更新成功（可能因空间容量已满而失败）
     */
    boolean updateSpaceUsedSize(Long spaceId, long deltaBytes, int deltaCount);

}
