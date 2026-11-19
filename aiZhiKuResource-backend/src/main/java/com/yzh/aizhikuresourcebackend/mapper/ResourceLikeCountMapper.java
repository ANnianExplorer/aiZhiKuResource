package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceLikeCount;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 点赞计数检查点 Mapper。
 *
 * <p>计数更新用 SQL 原子自增，不做“先查后改”：并发的点赞/取消
 * 都落在同一条 {@code ON DUPLICATE KEY UPDATE} 上，避免丢失更新。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Mapper
public interface ResourceLikeCountMapper extends BaseMapper<ResourceLikeCount> {

    /**
     * 原子累加计数；行不存在时先插入。
     *
     * <p>{@code GREATEST(likeCount + delta, 0)} 是最后一道防线：
     * 正常的版本裁决不应产生负数，但历史回填/人工修复可能让计数
     * 与关系短暂不一致，这里保证不会出现负点赞数。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param delta      增量，可为负
     * @return 受影响行数
     */
    @Insert("""
            INSERT INTO resource_like_count(targetType,targetId,likeCount)
            VALUES(#{targetType},#{targetId},GREATEST(#{delta},0))
            ON DUPLICATE KEY UPDATE likeCount=GREATEST(likeCount + #{delta},0)
            """)
    int addCount(@Param("targetType") String targetType,
                 @Param("targetId") Long targetId,
                 @Param("delta") Integer delta);

    /**
     * 计数行缺失时按给定值初始化；已存在则保持原值。
     *
     * <p>回填和测试场景使用，避免覆盖线上正在累加的计数。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param count      初始计数
     * @return 插入行数：1=初始化成功，0=已存在
     */
    @Insert("""
            INSERT IGNORE INTO resource_like_count(targetType,targetId,likeCount)
            VALUES(#{targetType},#{targetId},#{count})
            """)
    int insertIgnoreCount(@Param("targetType") String targetType,
                          @Param("targetId") Long targetId,
                          @Param("count") Long count);

    /**
     * 绝对值覆盖计数；对账使用。
     *
     * <p>对账以关系表 COUNT(*) 为事实值，不能用增量累加，否则历史偏差
     * 会永久保留。行不存在时插入，存在时直接覆盖。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param count      事实值
     * @return 受影响行数
     */
    @Insert("""
            INSERT INTO resource_like_count(targetType,targetId,likeCount)
            VALUES(#{targetType},#{targetId},#{count})
            ON DUPLICATE KEY UPDATE likeCount=#{count}
            """)
    int setCount(@Param("targetType") String targetType,
                 @Param("targetId") Long targetId,
                 @Param("count") Long count);

    /**
     * 批量计数应用：带符号累加，不做单批 GREATEST 截断。
     *
     * <p>回执乱序时检查点允许暂时为负；有效计数由“检查点 + 待计数”共同表达，
     * 单批 clamp 会把“先 -1 再 +1”永久抬高。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param delta      带符号增量
     * @return 更新行数；0 表示检查点缺行
     */
    @Update("""
            UPDATE resource_like_count
            SET likeCount = likeCount + #{delta}
            WHERE targetType = #{targetType} AND targetId = #{targetId}
            """)
    int addSignedCount(@Param("targetType") String targetType,
                       @Param("targetId") Long targetId,
                       @Param("delta") Long delta);

    /**
     * 读取有效计数：检查点 + 当前待计数回执的带符号总和。
     *
     * <p>两个部分在同一条 SELECT 的同一快照内读取；检查点缺行时返回 null，
     * 由服务层回源关系事实并记录异常。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 有效计数；检查点缺行时 null
     */
    @Select("""
            SELECT checkpoint.likeCount
              + COALESCE((SELECT SUM(CASE WHEN r.desiredState = 1 THEN 1 ELSE -1 END)
                          FROM like_command_receipt r
                          WHERE r.targetType = #{targetType}
                            AND r.targetId = #{targetId}
                            AND r.countPending = 1
                            AND r.outcome = 'APPLIED'
                            AND r.changed = 1), 0)
            FROM resource_like_count checkpoint
            WHERE checkpoint.targetType = #{targetType}
              AND checkpoint.targetId = #{targetId}
            """)
    Long selectEffectiveCount(@Param("targetType") String targetType,
                              @Param("targetId") Long targetId);

    /**
     * 检查点行是否存在；净增量为 0 时用于校验基线。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 1=存在，0=缺行
     */
    @Select("""
            SELECT COUNT(*) FROM resource_like_count
            WHERE targetType = #{targetType} AND targetId = #{targetId}
            """)
    int countRow(@Param("targetType") String targetType,
                 @Param("targetId") Long targetId);
}
