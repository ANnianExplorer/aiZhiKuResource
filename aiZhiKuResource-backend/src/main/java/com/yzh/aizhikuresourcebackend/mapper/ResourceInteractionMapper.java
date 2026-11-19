package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInteraction;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountAggregateVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
* @author yzh
* @description 针对表【resource_interaction(资源互动表（点赞+收藏，物理删除）)】的数据库操作Mapper
* @createDate 2026-06-23 15:45:42
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.ResourceInteraction
*/
@Mapper
public interface ResourceInteractionMapper extends BaseMapper<ResourceInteraction> {

    /**
     * 按资源聚合点赞关系数，作为全量对账的事实值。
     *
     * <p>只统计 {@code interactionType='like'}；收藏不进入
     * {@code resource_like_count}。结果列使用实体字段同名别名，
     * 与项目 {@code map-underscore-to-camel-case=false} 对齐。
     *
     * @return 每个资源的点赞关系数
     */
    @Select("""
            SELECT targetType, targetId, COUNT(*) AS total
            FROM resource_interaction
            WHERE interactionType = 'like'
            GROUP BY targetType, targetId
            """)
    List<LikeCountAggregateVO> aggregateLikeCounts();

    /**
     * 统计单个资源的点赞关系数；检查点缺行时的回源值。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 关系事实值
     */
    @Select("""
            SELECT COUNT(*) FROM resource_interaction
            WHERE targetType = #{targetType} AND targetId = #{targetId}
              AND interactionType = 'like'
            """)
    long countLikes(@Param("targetType") String targetType,
                    @Param("targetId") long targetId);
}




