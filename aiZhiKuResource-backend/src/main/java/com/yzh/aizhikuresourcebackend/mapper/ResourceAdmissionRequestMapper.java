package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceAdmissionRequest;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;


/**
 * 上传请求记录原子操作。
 *
 * <p>userId + requestId 唯一索引兜底并发的重复提交；
 * 状态更新由额度仓库统一构造条件。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Mapper
public interface ResourceAdmissionRequestMapper extends BaseMapper<ResourceAdmissionRequest> {

    @Insert("""
            INSERT IGNORE INTO resource_admission_request
                (userId, requestId, resourceType, operation, targetId, spaceId, fingerprint, sharedSubmission,
                 status, reservedBytes, actualBytes, resourceId, objectKey, usageDate,
                 userCountReserved, siteBytesReserved, siteCountReserved, failReason, createTime, updateTime)
            VALUES
                (#{userId}, #{requestId}, #{resourceType}, #{operation}, #{targetId}, #{spaceId},
                 #{fingerprint}, #{sharedSubmission}, #{status}, #{reservedBytes}, #{actualBytes},
                 #{resourceId}, #{objectKey}, #{usageDate}, #{userCountReserved}, #{siteBytesReserved},
                 #{siteCountReserved}, #{failReason}, NOW(), NOW())
            """)
    int insertIgnore(ResourceAdmissionRequest request);
}
