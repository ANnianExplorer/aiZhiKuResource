package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceUsageDaily;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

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

    /**
     * 幂等建档（新日期/新用户首次上传时）。
     */
    @Insert("INSERT IGNORE INTO `resource_usage_daily` "
            + "(`usageDate`, `dimension`, `subject`, `resourceType`, `usedCount`, `usedBytes`, `createdAt`, `updatedAt`) "
            + "VALUES (#{usageDate}, #{dimension}, #{subject}, #{resourceType}, 0, 0, NOW(), NOW())")
    int ensureRow(@Param("usageDate") LocalDate usageDate,
                  @Param("dimension") String dimension,
                  @Param("subject") String subject,
                  @Param("resourceType") String resourceType);

    /**
     * 条件扣减：只有“当前用量 + 本次增量”不超过上限时才成功。
     */
    @Update("UPDATE `resource_usage_daily` "
            + "SET `usedCount` = `usedCount` + #{countDelta}, `usedBytes` = `usedBytes` + #{bytesDelta}, `updatedAt` = NOW() "
            + "WHERE `usageDate` = #{usageDate} AND `dimension` = #{dimension} "
            + "AND `subject` = #{subject} AND `resourceType` = #{resourceType} "
            + "AND `usedCount` + #{countDelta} <= #{maxCount} AND `usedBytes` + #{bytesDelta} <= #{maxBytes}")
    int tryConsume(@Param("usageDate") LocalDate usageDate,
                   @Param("dimension") String dimension,
                   @Param("subject") String subject,
                   @Param("resourceType") String resourceType,
                   @Param("countDelta") long countDelta,
                   @Param("bytesDelta") long bytesDelta,
                   @Param("maxCount") long maxCount,
                   @Param("maxBytes") long maxBytes);

    /**
     * 结算差额：URL 导入预占单张上限后按实际字节回补。
     */
    @Update("UPDATE `resource_usage_daily` "
            + "SET `usedBytes` = `usedBytes` + #{delta}, `updatedAt` = NOW() "
            + "WHERE `usageDate` = #{usageDate} AND `dimension` = #{dimension} "
            + "AND `subject` = #{subject} AND `resourceType` = #{resourceType} "
            + "AND (`usedBytes` + #{delta}) >= 0 AND (`usedBytes` + #{delta}) <= #{maxBytes}")
    int adjustBytes(@Param("usageDate") LocalDate usageDate,
                    @Param("dimension") String dimension,
                    @Param("subject") String subject,
                    @Param("resourceType") String resourceType,
                    @Param("delta") long delta,
                    @Param("maxBytes") long maxBytes);

    /**
     * 释放预占（条件保证不出现负用量）。
     */
    @Update("UPDATE `resource_usage_daily` "
            + "SET `usedCount` = `usedCount` - #{countDelta}, `usedBytes` = `usedBytes` - #{bytesDelta}, `updatedAt` = NOW() "
            + "WHERE `usageDate` = #{usageDate} AND `dimension` = #{dimension} "
            + "AND `subject` = #{subject} AND `resourceType` = #{resourceType} "
            + "AND `usedCount` >= #{countDelta} AND `usedBytes` >= #{bytesDelta}")
    int refund(@Param("usageDate") LocalDate usageDate,
               @Param("dimension") String dimension,
               @Param("subject") String subject,
               @Param("resourceType") String resourceType,
               @Param("countDelta") long countDelta,
               @Param("bytesDelta") long bytesDelta);

    @Select("SELECT * FROM `resource_usage_daily` WHERE `usageDate` = #{usageDate} "
            + "AND `dimension` = #{dimension} AND `subject` = #{subject} "
            + "AND `resourceType` = #{resourceType} LIMIT 1")
    ResourceUsageDaily selectByKey(@Param("usageDate") LocalDate usageDate,
                                   @Param("dimension") String dimension,
                                   @Param("subject") String subject,
                                   @Param("resourceType") String resourceType);
}
