package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.LikeRelationState;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 点赞关系状态 Mapper。
 *
 * <p>常规 CRUD 由 MyBatis-Plus 提供；这里只额外提供“从历史关系初始化
 * 版本行”的原子插入，避免应用层先查再插的竞态。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Mapper
public interface LikeRelationStateMapper extends BaseMapper<LikeRelationState> {

    /**
     * 缺失版本行时从真实历史关系初始化；已存在时以排他锁“空更新”续租该行。
     *
     * <p>{@code liked} 由 EXISTS 子查询在数据库内原子计算，避免应用层先查再插的竞态。
     *
     * <p>⚠️ 这里绝不能用 {@code INSERT IGNORE}：并发插入同一唯一键时，失败方会对
     * 已存在的行加<b>共享锁</b>；若随后再 {@code SELECT ... FOR UPDATE} 升级<b>排他锁</b>，
     * 多个事务各持共享锁互相等待，就是典型的 S→X 锁升级死锁（40 并发首写同一资源时必现）。
     * {@code ON DUPLICATE KEY UPDATE id=id} 从第一次加锁就是排他锁，天然串行化，
     * 且不修改任何业务列。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param userId     用户 ID
     * @return 插入行数：1=初始化成功，0=仅续租已存在行（MySQL 对未变更行返回 0）
     */
    @Insert("""
            INSERT INTO like_relation_state(targetType,targetId,userId,liked,version)
            SELECT #{targetType},#{targetId},#{userId},
                   EXISTS(SELECT 1 FROM resource_interaction
                          WHERE targetType=#{targetType} AND targetId=#{targetId}
                            AND userId=#{userId} AND interactionType='like'), 0
            ON DUPLICATE KEY UPDATE id = id
            """)
    int initFromRelation(@Param("targetType") String targetType,
                         @Param("targetId") Long targetId,
                         @Param("userId") Long userId);
}
