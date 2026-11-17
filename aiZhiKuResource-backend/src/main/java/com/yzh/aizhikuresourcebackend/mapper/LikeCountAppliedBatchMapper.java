package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.LikeCountAppliedBatch;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;

/**
 * 计数排水幂等批次 Mapper。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Mapper
public interface LikeCountAppliedBatchMapper extends BaseMapper<LikeCountAppliedBatch> {

    /**
     * 占坑批次号；已存在返回 0。
     *
     * @param batchId   批次号
     * @param itemCount 本批资源数
     * @return 1=首次应用，0=已应用
     */
    @Insert("""
            INSERT IGNORE INTO like_count_applied_batch(batchId,itemCount)
            VALUES(#{batchId},#{itemCount})
            """)
    int insertIgnore(@Param("batchId") String batchId,
                     @Param("itemCount") int itemCount);

    /**
     * 清理过期批次记录。
     *
     * <p>保留期必须大于 WAL TTL（默认 7 天 > 24 小时），否则删除后旧 WAL
     * 重放会被当成新批次。
     *
     * @param before 早于该时间的记录删除
     * @return 删除行数
     */
    @Delete("DELETE FROM like_count_applied_batch WHERE createTime < #{before}")
    int deleteBefore(@Param("before") Date before);
}
