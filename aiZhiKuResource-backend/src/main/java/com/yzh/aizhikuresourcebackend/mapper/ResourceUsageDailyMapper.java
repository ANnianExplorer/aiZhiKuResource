package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceUsageDaily;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

/**
 * 上传额度日用量原子操作。
 *
 * <p>所有扣减都使用“条件 UPDATE + 影响行数判断”，不做先查后写。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Mapper
public interface ResourceUsageDailyMapper extends BaseMapper<ResourceUsageDaily> {

    @Insert("""
            INSERT IGNORE INTO resource_usage_daily
                (usageDate, dimension, subject, resourceType, usedCount, usedBytes, createTime, updateTime)
            VALUES (#{usageDate}, #{dimension}, #{subject}, #{resourceType}, 0, 0, NOW(), NOW())
            """)
    int ensureRow(@Param("usageDate") LocalDate usageDate,
                  @Param("dimension") String dimension,
                  @Param("subject") String subject,
                  @Param("resourceType") String resourceType);
}
