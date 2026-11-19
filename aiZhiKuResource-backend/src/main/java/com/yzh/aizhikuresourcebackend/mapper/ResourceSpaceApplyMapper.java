package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceSpaceApply;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
* @author yzh
* @description 针对表【resource_space_apply(资源跨空间共享映射表)】的数据库操作Mapper
* @createDate 2026-07-29 15:45:02
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.ResourceSpaceApply
*/
@Mapper
public interface ResourceSpaceApplyMapper extends BaseMapper<ResourceSpaceApply> {
    /**
     * 查询某个目标空间中所有已审批通过的共享资源 bizId 列表
     * 用于列表查询时，OR 上这些 ID，让目标空间成员看到分享进来的资源
     */
    List<Long> selectSharedBizIds(
            @Param("bizType") String bizType,
            @Param("targetSpaceId") Long targetSpaceId,
            @Param("status") String status
    );

    /**
     * 批量查询当前用户在资源获批共享的团队空间中的角色。
     *
     * @param bizType       资源类型
     * @param bizId         资源 ID
     * @param sourceSpaceId 资源当前所属空间
     * @param userId        当前用户 ID
     * @param spaceType     目标团队空间类型
     * @param status        审批通过状态
     * @return 当前有效的空间角色
     */
    @Select("""
            SELECT m.spaceRole FROM resource_space_apply a
            JOIN space s ON s.id=a.targetSpaceId AND s.isDelete=0 AND s.spaceType=#{spaceType}
            JOIN space_user m ON m.spaceId=s.id AND m.userId=#{userId}
            WHERE a.bizType=#{bizType} AND a.bizId=#{bizId}
              AND a.sourceSpaceId=#{sourceSpaceId} AND a.status=#{status}
            """)
    List<String> selectSharedTeamRoles(@Param("bizType") String bizType,
                                       @Param("bizId") long bizId,
                                       @Param("sourceSpaceId") long sourceSpaceId,
                                       @Param("userId") long userId,
                                       @Param("spaceType") int spaceType,
                                       @Param("status") String status);
}




