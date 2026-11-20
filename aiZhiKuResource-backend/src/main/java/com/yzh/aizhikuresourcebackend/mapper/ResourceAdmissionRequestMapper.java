package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceAdmissionRequest;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 上传请求记录原子操作。
 *
 * <p>userId + requestId 唯一索引兜底并发的重复提交；
 * confirm/release/reacquire 都是带状态条件的 UPDATE，保证恰好一次。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Mapper
public interface ResourceAdmissionRequestMapper extends BaseMapper<ResourceAdmissionRequest> {

    @Insert("INSERT IGNORE INTO `resource_admission_request` "
            + "(`userId`, `requestId`, `resourceType`, `operation`, `targetId`, `spaceId`, `fingerprint`, "
            + "`status`, `reservedBytes`, `actualBytes`, `resourceId`, `objectKey`, `usageDate`, "
            + "`userCountReserved`, `siteBytesReserved`, `siteCountReserved`, `failReason`, `createdAt`, `updatedAt`) "
            + "VALUES (#{userId}, #{requestId}, #{resourceType}, #{operation}, #{targetId}, #{spaceId}, #{fingerprint}, "
            + "#{status}, #{reservedBytes}, #{actualBytes}, #{resourceId}, #{objectKey}, #{usageDate}, "
            + "#{userCountReserved}, #{siteBytesReserved}, #{siteCountReserved}, #{failReason}, NOW(), NOW())")
    int insertIgnore(ResourceAdmissionRequest request);

    @Select("SELECT * FROM `resource_admission_request` WHERE `userId` = #{userId} "
            + "AND `requestId` = #{requestId} LIMIT 1")
    ResourceAdmissionRequest selectByUserAndRequest(@Param("userId") Long userId,
                                                    @Param("requestId") String requestId);

    @Update("UPDATE `resource_admission_request` "
            + "SET `status` = 'SETTLED', `actualBytes` = #{actualBytes}, `resourceId` = #{resourceId}, `updatedAt` = NOW() "
            + "WHERE `id` = #{id} AND `status` = 'RESERVED'")
    int settle(@Param("id") Long id,
               @Param("actualBytes") long actualBytes,
               @Param("resourceId") Long resourceId);

    @Update("UPDATE `resource_admission_request` "
            + "SET `status` = 'RELEASED', `failReason` = #{reason}, `updatedAt` = NOW() "
            + "WHERE `id` = #{id} AND `status` = 'RESERVED'")
    int release(@Param("id") Long id, @Param("reason") String reason);

    @Update("UPDATE `resource_admission_request` "
            + "SET `status` = 'RESERVED', `reservedBytes` = #{reservedBytes}, `actualBytes` = 0, "
            + "`resourceId` = NULL, `failReason` = NULL, `updatedAt` = NOW() "
            + "WHERE `id` = #{id} AND `status` = 'RELEASED'")
    int reacquire(@Param("id") Long id, @Param("reservedBytes") long reservedBytes);

    @Update("UPDATE `resource_admission_request` "
            + "SET `objectKey` = #{objectKey}, `updatedAt` = NOW() WHERE `id` = #{id}")
    int updateObjectKey(@Param("id") Long id, @Param("objectKey") String objectKey);

    @Select("SELECT * FROM `resource_admission_request` "
            + "WHERE `status` = 'RESERVED' AND `updatedAt` < #{before} "
            + "ORDER BY `updatedAt` ASC LIMIT #{limit}")
    List<ResourceAdmissionRequest> selectStaleReserved(@Param("before") LocalDateTime before,
                                                       @Param("limit") int limit);
}
