package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yzh.aizhikuresourcebackend.domain.dto.spaceUser.SpaceUserAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.spaceUser.SpaceUserQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.SpaceUser;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.vo.spaceUser.SpaceUserVO;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
* @author yzh
* @description 针对表【space_user(空间用户关联)】的数据库操作Service
* @createDate 2026-05-05 17:42:38
*/
public interface SpaceUserService extends IService<SpaceUser> {

    /**
     * 添加空间用户
     *
     * @param spaceUserAddRequest 添加空间用户请求
     * @return 添加的空间用户ID
     */
    long addSpaceUser(SpaceUserAddRequest spaceUserAddRequest);

    /**
     * 获取空间用户列表
     *
     * @param spaceUserList 空间用户列表
     * @return 空间用户VO列表
     */
    List<SpaceUserVO> getSpaceUserVOList(List<SpaceUser> spaceUserList);

    /**
     * 获取空间用户
     *
     * @param spaceUser 空间用户
     * @param request   请求
     * @return 空间用户VO
     */
    SpaceUserVO getSpaceUserVO(SpaceUser spaceUser, HttpServletRequest request);

    /**
     * 校验空间用户
     *
     * @param spaceUser  空间用户
     * @param add        是否为创建校验
     */
    void validSpaceUser(SpaceUser spaceUser, boolean add);

    /**
     * 获取查询条件
     *
     * @param spaceUserQueryRequest 获取查询条件请求
     * @return 查询条件
     */
    QueryWrapper<SpaceUser> getQueryWrapper(SpaceUserQueryRequest spaceUserQueryRequest);
}
