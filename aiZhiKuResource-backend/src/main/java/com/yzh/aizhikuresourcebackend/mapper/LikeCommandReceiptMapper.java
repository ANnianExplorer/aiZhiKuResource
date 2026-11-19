package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.LikeCommandReceipt;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Date;
import java.util.List;

/**
 * 点赞命令回执 Mapper。
 *
 * <p>普通查询/更新使用 MyBatis-Plus；批量计数的领取和清标记用显式 SQL，
 * 保证 {@code FOR UPDATE SKIP LOCKED} 与单事务语义可控。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Mapper
public interface LikeCommandReceiptMapper extends BaseMapper<LikeCommandReceipt> {

    /**
     * 领取一批待计数回执。
     *
     * <p>只领取 APPLIED + changed + countPending 的行；按 id 排序让多实例
     * 按相同顺序竞争，SKIP LOCKED 避免互相等待。调用方必须在事务内执行。
     *
     * @param limit 单批上限
     * @return 待计数回执
     */
    @Select("""
            SELECT * FROM like_command_receipt
            WHERE countPending = 1
              AND outcome = 'APPLIED'
              AND changed = 1
            ORDER BY id
            LIMIT #{limit}
            FOR UPDATE SKIP LOCKED
            """)
    List<LikeCommandReceipt> selectPendingCountsForUpdate(@Param("limit") int limit);

    /**
     * 清除本批回执的待计数标记；必须与检查点更新在同一事务。
     *
     * @param ids 回执主键
     * @return 更新行数
     */
    @Update("""
            <script>
            UPDATE like_command_receipt
            SET countPending = 0
            WHERE id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">
              #{id}
            </foreach>
            </script>
            """)
    int clearPending(@Param("ids") List<Long> ids);

    /**
     * 统计全局待计数回执数。
     *
     * @return 待计数行数
     */
    @Select("SELECT COUNT(*) FROM like_command_receipt WHERE countPending = 1")
    long countPendingAll();

    /**
     * 最老待计数回执年龄（秒）。
     *
     * @return 秒数；没有待计数回执时为 0
     */
    @Select("""
            SELECT COALESCE(TIMESTAMPDIFF(SECOND, MIN(createTime), NOW()), 0)
            FROM like_command_receipt WHERE countPending = 1
            """)
    long oldestPendingSeconds();

    /**
     * 统计指定目标的待计数回执数；检查点缺行时用于判定异常。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 待计数行数
     */
    @Select("""
            SELECT COUNT(*) FROM like_command_receipt
            WHERE targetType = #{targetType} AND targetId = #{targetId}
              AND countPending = 1
            """)
    long countPendingForTarget(@Param("targetType") String targetType,
                               @Param("targetId") long targetId);

    /**
     * 删除过期的终态回执；只删 countPending=0 的 APPLIED/CONFLICT/REJECTED。
     *
     * <p>ACCEPTED/PROCESSING 和所有待计数回执永不在这里删除。
     *
     * @param before 早于该时间
     * @param limit  单批上限
     * @return 删除行数
     */
    @Delete("""
            DELETE FROM like_command_receipt
            WHERE countPending = 0
              AND outcome IN ('APPLIED', 'CONFLICT', 'REJECTED')
              AND createTime < #{before}
            ORDER BY id
            LIMIT #{limit}
            """)
    int deleteTerminalBefore(@Param("before") Date before, @Param("limit") int limit);
}
