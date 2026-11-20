package com.yzh.aizhikuresourcebackend.manager.upload;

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
import java.time.LocalDateTime;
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
            ResourceAdmissionRequest existing = requestMapper.selectByUserAndRequest(
                    command.getUserId(), command.getRequestId());
            return new UploadReserveOutcome(toRecord(existing), false);
        }
        consume(command);
        ResourceAdmissionRequest saved = requestMapper.selectByUserAndRequest(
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
        int updated = requestMapper.reacquire(recordId, command.getReservedBytes());
        if (updated == 0) {
            return new UploadReserveOutcome(toRecord(requestMapper.selectById(recordId)), false);
        }
        consume(command);
        return new UploadReserveOutcome(toRecord(requestMapper.selectById(recordId)), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean confirm(long recordId, long actualBytes, Long resourceId) {
        ResourceAdmissionRequest row = requestMapper.selectById(recordId);
        if (row == null) {
            return false;
        }
        int updated = requestMapper.settle(recordId, actualBytes, resourceId);
        if (updated == 0) {
            return false;
        }
        long reservedBytes = row.getReservedBytes() == null ? 0L : row.getReservedBytes();
        long delta = actualBytes - reservedBytes;
        if (Boolean.TRUE.equals(row.getSiteBytesReserved()) && delta != 0L && row.getUsageDate() != null) {
            int adjusted = usageMapper.adjustBytes(
                    row.getUsageDate(), DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE,
                    delta, properties.getDaily().getSiteBytes());
            if (adjusted == 0) {
                throw new UploadQuotaExceededException(DIM_SITE_BYTES, 0L);
            }
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean release(long recordId, String reason) {
        ResourceAdmissionRequest row = requestMapper.selectById(recordId);
        if (row == null) {
            return false;
        }
        int updated = requestMapper.release(recordId, reason);
        if (updated == 0) {
            return false;
        }
        if (Boolean.TRUE.equals(row.getUserCountReserved())) {
            usageMapper.refund(row.getUsageDate(), DIM_USER_COUNT, String.valueOf(row.getUserId()),
                    row.getResourceType(), 1L, 0L);
        }
        long reservedBytes = row.getReservedBytes() == null ? 0L : row.getReservedBytes();
        if (Boolean.TRUE.equals(row.getSiteBytesReserved()) && reservedBytes > 0L) {
            usageMapper.refund(row.getUsageDate(), DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE,
                    0L, reservedBytes);
        }
        if (Boolean.TRUE.equals(row.getSiteCountReserved())) {
            usageMapper.refund(row.getUsageDate(), DIM_SITE_COUNT, SITE_SUBJECT,
                    row.getResourceType(), 1L, 0L);
        }
        return true;
    }

    @Override
    public void markObjectKey(long recordId, String objectKey) {
        requestMapper.updateObjectKey(recordId, objectKey);
    }

    @Override
    public Optional<UploadRequestRecord> findRequest(long userId, String requestId) {
        return Optional.ofNullable(requestMapper.selectByUserAndRequest(userId, requestId))
                .map(this::toRecord);
    }

    @Override
    public List<UploadRequestRecord> findStaleReserved(LocalDateTime before, int limit) {
        return requestMapper.selectStaleReserved(before, limit).stream()
                .map(this::toRecord)
                .toList();
    }

    @Override
    public long usedCount(LocalDate usageDate, String dimension, String subject, String resourceType) {
        ResourceUsageDaily row = usageMapper.selectByKey(usageDate, dimension, subject, resourceType);
        return row == null || row.getUsedCount() == null ? 0L : row.getUsedCount();
    }

    @Override
    public long usedBytes(LocalDate usageDate, String subject, String resourceType) {
        ResourceUsageDaily row = usageMapper.selectByKey(usageDate, DIM_SITE_BYTES, subject, resourceType);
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
        int updated = usageMapper.tryConsume(usageDate, dimension, subject, resourceType,
                1L, 0L, maxCount, Long.MAX_VALUE);
        if (updated == 0) {
            ResourceUsageDaily row = usageMapper.selectByKey(usageDate, dimension, subject, resourceType);
            long used = row == null || row.getUsedCount() == null ? 0L : row.getUsedCount();
            throw new UploadQuotaExceededException(dimension, Math.max(0L, maxCount - used));
        }
    }

    private void consumeBytes(LocalDate usageDate, long bytes, long maxBytes) {
        usageMapper.ensureRow(usageDate, DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE);
        int updated = usageMapper.tryConsume(usageDate, DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE,
                0L, bytes, Long.MAX_VALUE, maxBytes);
        if (updated == 0) {
            ResourceUsageDaily row = usageMapper.selectByKey(
                    usageDate, DIM_SITE_BYTES, SITE_SUBJECT, SITE_BYTES_TYPE);
            long used = row == null || row.getUsedBytes() == null ? 0L : row.getUsedBytes();
            throw new UploadQuotaExceededException(DIM_SITE_BYTES, Math.max(0L, maxBytes - used));
        }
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
                .updatedAt(row.getUpdatedAt())
                .build();
    }
}
