package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * @author yzh
 * @description 针对表【workflow_instance(工作流实例表)】的数据库操作Mapper
 * @createDate 2026-07-27 14:43:16
 * @Entity com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance
 */
@Mapper
public interface WorkflowInstanceMapper extends BaseMapper<WorkflowInstance> {
    /**
     * SELECT ... FOR UPDATE NOWAIT（MySQL 8.0+，避免长时间等锁）
     */
    WorkflowInstance selectByIdForUpdate(@Param("id") Long id);

    /**
     * 按生成列 pendingKey 当前读查询进行中实例（命中唯一索引 uk_biz_pending，避免 RR 快照读看不到并发刚提交的记录）
     */
    WorkflowInstance selectPendingByKeyForShare(@Param("pendingKey") String pendingKey);

    // 实现原理是：SELECT ... FOR UPDATE NOWAIT
    // 悲观锁的语义是：锁住数据，并等待锁的释放。
    // 解释：悲观锁是指在访问数据时，假设其他事务会修改数据，因此在读取数据时就会加锁，防止其他事务修改数据。悲观锁通常使用数据库的锁机制来实现，例如 SELECT ... FOR UPDATE。
    // NOWAIT：立即返回，不等待锁的释放。
    /**
     * <!-- WorkflowInstanceMapper.xml -->
     *     <select id="selectByIdForUpdate" resultMap="BaseResultMap">
     *         SELECT <include refid="Base_Column_List"/>
     *         FROM workflow_instance
     *         WHERE id = #{id}
     *         AND isDelete = 0
     *         FOR UPDATE NOWAIT
     *     </select>
     */
}




