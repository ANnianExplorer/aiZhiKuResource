package com.yzh.aizhikuresourcebackend.manager.upload;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.yzh.aizhikuresourcebackend.config.ResourceAdmissionProperties;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceAdmissionRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceUsageDaily;
import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import com.yzh.aizhikuresourcebackend.exception.UploadQuotaExceededException;
import com.yzh.aizhikuresourcebackend.mapper.ResourceAdmissionRequestMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceUsageDailyMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * MySQL 事务版上传额度预占。
 *
 * <p>预占 = INSERT IGNORE 请求记录 + 条件 UPDATE 日用量；
 * 任一条件更新失败都抛 {@code UploadQuotaExceededException}，整个事务回滚，
 * 不留下“扣了一半”的用量或请求记录。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Component
@Slf4j
public class MySqlUploadQuotaStore implements UploadQuotaStore {

    @Resource
    private ResourceAdmissionRequestMapper requestMapper;

    @Resource
    private ResourceUsageDailyMapper usageMapper;

    @Resource
    private ResourceAdmissionProperties properties;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UploadReserveOutcome reserve(UploadReserveCommand command) {
        ResourceAdmissionRequest row = newRequestRow(command);
        int inserted = requestMapper.insertIgnore(row);
        if (inserted == 0) {
            ResourceAdmissionRequest existing = selectRequest(
                    command.getUserId(), command.getRequestId());
            return new UploadReserveOutcome(toRecord(existing), false);
        }
        consume(command);
        ResourceAdmissionRequest saved = selectRequest(
                command.getUserId(), command.getRequestId());
        return new UploadReserveOutcome(toRecord(saved), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UploadReserveOutcome reacquire(long recordId, UploadReserveCommand command) {
        ResourceAdmissionRequest row = requestMapper.selectById(recordId);
        if (row == null || !STATUS_RELEASED.equals(row.getStatus())) {
            return new UploadReserveOutcome(toRecord(row), false);
        }
        int updated = requestMapper.update(null, new LambdaUpdateWrapper<ResourceAdmissionRequest>()
                .eq(ResourceAdmissionRequest::getId, recordId)
                .eq(ResourceAdmissionRequest::getStatus, STATUS_RELEASED)
                .set(ResourceAdmissionRequest::getStatus, STATUS_RESERVED)
                .setSql("attempt = attempt + 1")
                .set(ResourceAdmissionRequest::getUsageDate, command.getUsageDate())
                .set(ResourceAdmissionRequest::getReservedBytes, command.getReservedBytes())
                .set(ResourceAdmissionRequest::getUserCountReserved, command.isUserCountUsage())
                .set(ResourceAdmissionRequest::getSiteBytesReserved, command.isSiteBytesUsage())
                .set(ResourceAdmissionRequest::getSiteCountReserved, command.isSiteCountUsage())
                .set(ResourceAdmissionRequest::getSharedSubmission, command.isSharedSubmission())
                .set(ResourceAdmissionRequest::getActualBytes, 0L)
                .set(ResourceAdmissionRequest::getObjectKey, null)
                .set(ResourceAdmissionRequest::getResourceId, null)
                .set(ResourceAdmissionRequest::getFailReason, null)
                .setSql("updateTime = NOW()"));
        if (updated == 0) {
            return new UploadReserveOutcome(toRecord(requestMapper.selectById(recordId)), false);
        }
        consume(command);
        return new UploadReserveOutcome(toRecord(requestMapper.selectById(recordId)), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean confirm(long recordId, long attempt, long actualBytes, Long resourceId) {
        ResourceAdmissionRequest row = requestMapper.selectById(recordId);
        if (row == null) {
            return false;
        }
        int updated = requestMapper.update(null, requestUpdate(recordId, attempt, STATUS_RESERVED)
                .set(ResourceAdmissionRequest::getStatus, STATUS_SETTLED)
                .set(ResourceAdmissionRequest::getActualBytes, actualBytes)
                .set(ResourceAdmissionRequest::getResourceId, resourceId)
                .setSql("updateTime = NOW()"));
        if (updated == 0) {
            return false;
        }
        long reservedBytes = row.getReservedBytes() == null ? 0L : row.getReservedBytes();
        long delta = actualBytes - reservedBytes;
        if (Boolean.TRUE.equals(row.getSiteBytesReserved()) && delta != 0L && row.getUsageDate() != null) {
            int adjusted = usageMapper.update(null,
                    usageUpdate(row.getUsageDate(), DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE)
                            .setSql("usedBytes = usedBytes + {0}", delta)
                            .setSql("updateTime = NOW()")
                            .apply("usedBytes + {0} BETWEEN 0 AND {1}", delta, properties.getDaily().getSiteBytes()));
            if (adjusted == 0) {
                throw new UploadQuotaExceededException(DIM_SITE_BYTES, 0L);
            }
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean release(long recordId, long attempt, String reason) {
        return release(recordId, attempt, reason, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean expire(long recordId, long attempt, int staleSeconds) {
        return release(recordId, attempt, "stale reservation", staleSeconds);
    }

    private boolean release(long recordId, long attempt, String reason, Integer staleSeconds) {
        ResourceAdmissionRequest row = requestMapper.selectById(recordId);
        if (row == null) {
            return false;
        }
        int updated = requestMapper.update(null, requestUpdate(recordId, attempt, STATUS_RESERVED)
                .setSql("status = IF(objectKey IS NULL, {0}, {1})", STATUS_RELEASED, STATUS_CLEANUP_PENDING)
                .set(ResourceAdmissionRequest::getFailReason, reason)
                .setSql("updateTime = NOW()")
                .apply(staleSeconds != null, "updateTime < TIMESTAMPADD(SECOND, -{0}, NOW())", staleSeconds));
        if (updated == 0) {
            return false;
        }
        if (Boolean.TRUE.equals(row.getUserCountReserved())) {
            refund(row.getUsageDate(), DIM_USER_COUNT, String.valueOf(row.getUserId()),
                    row.getResourceType(), 1L, 0L);
        }
        long reservedBytes = row.getReservedBytes() == null ? 0L : row.getReservedBytes();
        if (Boolean.TRUE.equals(row.getSiteBytesReserved()) && reservedBytes > 0L) {
            refund(row.getUsageDate(), DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE,
                    0L, reservedBytes);
        }
        if (Boolean.TRUE.equals(row.getSiteCountReserved())) {
            refund(row.getUsageDate(), DIM_SITE_COUNT, SITE_SUBJECT,
                    row.getResourceType(), 1L, 0L);
        }
        return true;
    }

    @Override
    public boolean markObjectKey(long recordId, long attempt, String objectKey) {
        return requestMapper.update(null, requestUpdate(recordId, attempt, STATUS_RESERVED)
                .set(ResourceAdmissionRequest::getObjectKey, objectKey)
                .setSql("updateTime = NOW()")) == 1;
    }

    @Override
    public Optional<UploadRequestRecord> findRequest(long userId, String requestId) {
        return Optional.ofNullable(selectRequest(userId, requestId))
                .map(this::toRecord);
    }

    @Override
    public List<UploadRequestRecord> findStaleReserved(int staleSeconds, int limit) {
        return requestMapper.selectList(new LambdaQueryWrapper<ResourceAdmissionRequest>()
                        .eq(ResourceAdmissionRequest::getStatus, STATUS_RESERVED)
                        .apply("updateTime < TIMESTAMPADD(SECOND, -{0}, NOW())", staleSeconds)
                        .orderByAsc(ResourceAdmissionRequest::getUpdateTime)
                        .last("LIMIT " + limit))
                .stream().map(this::toRecord).toList();
    }

    @Override
    public List<UploadRequestRecord> findPendingCleanup(int limit) {
        return requestMapper.selectList(new LambdaQueryWrapper<ResourceAdmissionRequest>()
                        .eq(ResourceAdmissionRequest::getStatus, STATUS_CLEANUP_PENDING)
                        .orderByAsc(ResourceAdmissionRequest::getUpdateTime, ResourceAdmissionRequest::getId)
                        .last("LIMIT " + limit))
                .stream().map(this::toRecord).toList();
    }

    @Override
    public void finishCleanup(long recordId, long attempt) {
        requestMapper.update(null, requestUpdate(recordId, attempt, STATUS_CLEANUP_PENDING)
                .set(ResourceAdmissionRequest::getStatus, STATUS_RELEASED)
                .set(ResourceAdmissionRequest::getObjectKey, null));
    }

    @Override
    public void deferCleanup(long recordId, long attempt) {
        requestMapper.update(null, requestUpdate(recordId, attempt, STATUS_CLEANUP_PENDING)
                .setSql("updateTime = NOW()"));
    }

    @Override
    public long usedCount(LocalDate usageDate, String dimension, String subject, String resourceType) {
        ResourceUsageDaily row = selectUsage(usageDate, dimension, subject, resourceType);
        return row == null || row.getUsedCount() == null ? 0L : row.getUsedCount();
    }

    @Override
    public long usedBytes(LocalDate usageDate, String subject, String resourceType) {
        ResourceUsageDaily row = selectUsage(usageDate, DIM_SITE_BYTES, subject, resourceType);
        return row == null || row.getUsedBytes() == null ? 0L : row.getUsedBytes();
    }

    // ───────────────────────── 内部 ─────────────────────────

    private void consume(UploadReserveCommand command) {
        if (command.isUserCountUsage()) {
            consumeCount(command.getUsageDate(), DIM_USER_COUNT, String.valueOf(command.getUserId()),
                    command.getResourceType(), command.getUserCountLimit());
        }
        if (command.isSiteBytesUsage()) {
            consumeBytes(command.getUsageDate(), command.getReservedBytes(), command.getSiteBytesLimit());
        }
        if (command.isSiteCountUsage()) {
            consumeCount(command.getUsageDate(), DIM_SITE_COUNT, SITE_SUBJECT,
                    command.getResourceType(), command.getSiteCountLimit());
        }
    }

    private void consumeCount(LocalDate usageDate, String dimension, String subject,
                              String resourceType, long maxCount) {
        usageMapper.ensureRow(usageDate, dimension, subject, resourceType);
        int updated = tryConsume(usageDate, dimension, subject, resourceType,
                1L, 0L, maxCount, Long.MAX_VALUE);
        if (updated == 0) {
            ResourceUsageDaily row = selectUsage(usageDate, dimension, subject, resourceType);
            long used = row == null || row.getUsedCount() == null ? 0L : row.getUsedCount();
            throw new UploadQuotaExceededException(dimension, Math.max(0L, maxCount - used));
        }
    }

    private void consumeBytes(LocalDate usageDate, long bytes, long maxBytes) {
        usageMapper.ensureRow(usageDate, DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE);
        int updated = tryConsume(usageDate, DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE,
                0L, bytes, Long.MAX_VALUE, maxBytes);
        if (updated == 0) {
            ResourceUsageDaily row = selectUsage(
                    usageDate, DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE);
            long used = row == null || row.getUsedBytes() == null ? 0L : row.getUsedBytes();
            throw new UploadQuotaExceededException(DIM_SITE_BYTES, Math.max(0L, maxBytes - used));
        }
    }

    private ResourceAdmissionRequest selectRequest(long userId, String requestId) {
        return requestMapper.selectOne(new LambdaQueryWrapper<ResourceAdmissionRequest>()
                .eq(ResourceAdmissionRequest::getUserId, userId)
                .eq(ResourceAdmissionRequest::getRequestId, requestId));
    }

    private LambdaUpdateWrapper<ResourceAdmissionRequest> requestUpdate(long recordId, long attempt, String status) {
        return new LambdaUpdateWrapper<ResourceAdmissionRequest>()
                .eq(ResourceAdmissionRequest::getId, recordId)
                .eq(ResourceAdmissionRequest::getAttempt, attempt)
                .eq(ResourceAdmissionRequest::getStatus, status);
    }

    private ResourceUsageDaily selectUsage(LocalDate date, String dimension, String subject, String resourceType) {
        return usageMapper.selectOne(new LambdaQueryWrapper<ResourceUsageDaily>()
                .eq(ResourceUsageDaily::getUsageDate, date)
                .eq(ResourceUsageDaily::getDimension, dimension)
                .eq(ResourceUsageDaily::getSubject, subject)
                .eq(ResourceUsageDaily::getResourceType, resourceType));
    }

    private LambdaUpdateWrapper<ResourceUsageDaily> usageUpdate(LocalDate date, String dimension,
                                                               String subject, String resourceType) {
        return new LambdaUpdateWrapper<ResourceUsageDaily>()
                .eq(ResourceUsageDaily::getUsageDate, date)
                .eq(ResourceUsageDaily::getDimension, dimension)
                .eq(ResourceUsageDaily::getSubject, subject)
                .eq(ResourceUsageDaily::getResourceType, resourceType);
    }

    private int tryConsume(LocalDate date, String dimension, String subject, String resourceType,
                           long count, long bytes, long maxCount, long maxBytes) {
        return usageMapper.update(null, usageUpdate(date, dimension, subject, resourceType)
                .setSql("usedCount = usedCount + {0}", count)
                .setSql("usedBytes = usedBytes + {0}", bytes)
                .setSql("updateTime = NOW()")
                .apply("usedCount + {0} <= {1}", count, maxCount)
                .apply("usedBytes + {0} <= {1}", bytes, maxBytes));
    }

    private void refund(LocalDate date, String dimension, String subject, String resourceType,
                        long count, long bytes) {
        usageMapper.update(null, usageUpdate(date, dimension, subject, resourceType)
                .setSql("usedCount = usedCount - {0}", count)
                .setSql("usedBytes = usedBytes - {0}", bytes)
                .setSql("updateTime = NOW()")
                .ge(ResourceUsageDaily::getUsedCount, count)
                .ge(ResourceUsageDaily::getUsedBytes, bytes));
    }

    private ResourceAdmissionRequest newRequestRow(UploadReserveCommand command) {
        ResourceAdmissionRequest row = new ResourceAdmissionRequest();
        row.setUserId(command.getUserId());
        row.setRequestId(command.getRequestId());
        row.setResourceType(command.getResourceType());
        row.setOperation(command.getOperation() == null ? null : command.getOperation().name());
        row.setTargetId(command.getTargetId());
        row.setSpaceId(command.getSpaceId());
        row.setFingerprint(command.getFingerprint());
        row.setSharedSubmission(command.isSharedSubmission());
        row.setStatus(STATUS_RESERVED);
        row.setReservedBytes(command.getReservedBytes());
        row.setActualBytes(0L);
        row.setUsageDate(command.getUsageDate());
        row.setUserCountReserved(command.isUserCountUsage());
        row.setSiteBytesReserved(command.isSiteBytesUsage());
        row.setSiteCountReserved(command.isSiteCountUsage());
        return row;
    }

    private UploadRequestRecord toRecord(ResourceAdmissionRequest row) {
        if (row == null) {
            return null;
        }
        UploadOperationEnum operation = null;
        if (row.getOperation() != null) {
            try {
                operation = UploadOperationEnum.valueOf(row.getOperation());
            } catch (IllegalArgumentException e) {
                log.warn("未知上传操作类型: {}", row.getOperation());
            }
        }
        return UploadRequestRecord.builder()
                .id(row.getId())
                .attempt(row.getAttempt())
                .sharedSubmission(row.getSharedSubmission())
                .userId(row.getUserId())
                .requestId(row.getRequestId())
                .resourceType(row.getResourceType())
                .operation(operation)
                .targetId(row.getTargetId())
                .spaceId(row.getSpaceId())
                .fingerprint(row.getFingerprint())
                .status(row.getStatus())
                .reservedBytes(row.getReservedBytes() == null ? 0L : row.getReservedBytes())
                .actualBytes(row.getActualBytes() == null ? 0L : row.getActualBytes())
                .resourceId(row.getResourceId())
                .objectKey(row.getObjectKey())
                .usageDate(row.getUsageDate())
                .userCountReserved(Boolean.TRUE.equals(row.getUserCountReserved()))
                .siteBytesReserved(Boolean.TRUE.equals(row.getSiteBytesReserved()))
                .siteCountReserved(Boolean.TRUE.equals(row.getSiteCountReserved()))
                .updatedAt(row.getUpdateTime())
                .build();
    }
}
