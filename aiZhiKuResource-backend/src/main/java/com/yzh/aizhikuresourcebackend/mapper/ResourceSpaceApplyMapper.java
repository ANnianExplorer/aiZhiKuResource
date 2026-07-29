package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceSpaceApply;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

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
}




