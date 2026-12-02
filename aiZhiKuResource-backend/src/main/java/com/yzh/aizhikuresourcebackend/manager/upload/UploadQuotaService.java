package com.yzh.aizhikuresourcebackend.manager.upload;

import com.yzh.aizhikuresourcebackend.config.ResourceAdmissionProperties;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.UploadAdmissionException;
import com.yzh.aizhikuresourcebackend.exception.UploadQuotaExceededException;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import java.util.function.Function;
import com.yzh.aizhikuresourcebackend.utils.RateLimitUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 上传额度准入服务：在 COS 写入、远程抓图与转码之前完成频控、日额度预占与幂等绑定。
 *
 * <p>顺序刻意固定为“先计尝试再校验文件”：
 * <ol>
 *   <li>短期频控（Redis 原子计数）——失败请求也计数；</li>
 *   <li>分类型开关、视频邀请、URL 导入管理员限制；</li>
 *   <li>大小/类型/时长校验；</li>
 *   <li>MySQL 事务预占个人份数、全站字节、全站公开申请数。</li>
 * </ol>
 * 任一额度存储不可用都返回 503，先不接收新文件。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Component
@Slf4j
public class UploadQuotaService {

    private static final DateTimeFormatter RESET_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Resource
    private ResourceAdmissionProperties properties;

    @Resource
    private UploadQuotaStore quotaStore;

    @Resource
    private CosManager cosManager;

    @Resource
    private RateLimitUtils rateLimitUtils;

    @Resource
    private VideoDurationProber videoDurationProber;

    /** 默认北京自然日；测试可替换为可控时钟。 */
    private Clock clock = Clock.system(ZoneId.of("Asia/Shanghai"));

    // ───────────────────────── 对外入口 ─────────────────────────

    /**
     * 申请上传准入。
     *
     * @param request 准入请求
     * @return 准入凭证（可能为已结算的幂等结果，或总开关关闭的空凭证）
     */
    public UploadAdmission begin(UploadAdmissionRequest request) {
        validateRequest(request);
        if (!properties.isEnabled()) {
            return UploadAdmission.noop();
        }
        request.setRequestId(UploadRequestIds.normalize(request.getRequestId()));
        checkRateLimit(request);
        checkEntitlement(request);
        checkContent(request);

        LocalDate usageDate = LocalDate.now(clock);
        long reservedBytes = resolveReservedBytes(request);
        String fingerprint = request.getFile() != null
                ? UploadFingerprints.of(request.getFile())
                : UploadFingerprints.ofText(request.getFingerprintSource() == null
                ? request.getRequestId() : request.getFingerprintSource());
        boolean siteCountUsage = request.isSharedSubmission() && isPublicApplicationType(request.getResourceType());
        // 编辑转公开只占全站公开申请额度，不消耗个人日上传份数（同一个文件没有重新上传）
        boolean userCountUsage = !request.isAdmin()
                && request.getOperation() != UploadOperationEnum.EDIT_TO_SHARED;

        UploadReserveCommand command = UploadReserveCommand.builder()
                .userId(request.getUserId())
                .requestId(request.getRequestId())
                .resourceType(request.getResourceType())
                .operation(request.getOperation())
                .targetId(request.getTargetId())
                .spaceId(request.getSpaceId())
                .fingerprint(fingerprint)
                .sharedSubmission(request.isSharedSubmission())
                .reservedBytes(reservedBytes)
                .usageDate(usageDate)
                .userCountUsage(userCountUsage)
                .userCountLimit(dailyCountLimit(request.getResourceType()))
                .siteBytesUsage(reservedBytes > 0)
                .siteBytesLimit(properties.getDaily().getSiteBytes())
                .siteCountUsage(siteCountUsage)
                .siteCountLimit(siteApplicationLimit(request.getResourceType()))
                .build();
        return reserve(command, request);
    }

    /**
     * 领取视频凭证：只做频控与邀请校验，不扣份数（真正上传时才扣）。
     */
    public void checkCredential(UploadAdmissionRequest request) {
        validateRequest(request);
        if (!properties.isEnabled()) {
            return;
        }
        checkRateLimit(request);
        checkEntitlement(request);
    }

    /**
     * 成功落库时确认：必须在资源持久化的同一事务内调用。
     */
    public void confirm(UploadAdmission admission, long actualBytes, Long resourceId) {
        if (admission == null || admission.isNoop() || admission.isAlreadyCompleted()) {
            return;
        }
        try {
            boolean settled = quotaStore.confirm(admission.getRecordId(), admission.getAttempt(), Math.max(0L, actualBytes), resourceId);
            if (!settled) {
                throw conflict("上传预占已失效，请重试");
            }
        } catch (UploadAdmissionException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("上传额度确认失败 recordId={}", admission.getRecordId(), e);
            throw new UploadAdmissionException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE,
                    "上传额度服务暂不可用，请稍后重试", null);
        }
    }

    /**
     * 编辑转公开场景的尽力确认：编辑已提交，确认失败只记录日志，不回滚业务。
     */
    public boolean confirmQuietly(UploadAdmission admission, long actualBytes, Long resourceId) {
        try {
            confirm(admission, actualBytes, resourceId);
            return true;
        } catch (RuntimeException e) {
            log.error("编辑转公开额度确认失败，保留预占记录 recordId={}",
                    admission == null ? null : admission.getRecordId(), e);
            return false;
        }
    }

    /**
     * 明确失败时释放：条件更新保证只释放一次；释放失败不覆盖原始异常。
     */
    public void release(UploadAdmission admission, String reason) {
        if (admission == null || admission.isNoop() || admission.isAlreadyCompleted()) {
            return;
        }
        try {
            quotaStore.release(admission.getRecordId(), admission.getAttempt(), truncate(reason == null ? "upload failed" : reason, 200));
        } catch (RuntimeException e) {
            log.error("释放上传额度失败 recordId={}", admission.getRecordId(), e);
        }
    }

    /** Register the attempt's own prefix before COS writes and verify ownership as I/O returns. */
    public <T> T uploadObject(UploadAdmission admission, String basePrefix, Function<String, T> upload) {
        if (admission == null || admission.isNoop()) {
            return upload.apply(basePrefix);
        }
        String prefix = basePrefix + "/upload-" + admission.getRecordId() + "-" + admission.getAttempt();
        String cleanupPrefix = prefix + "/";
        if (!quotaStore.markObjectKey(admission.getRecordId(), admission.getAttempt(), cleanupPrefix)) {
            throw conflict("上传预占已失效，请重试");
        }

        T result;
        try {
            result = upload.apply(prefix);
        } catch (RuntimeException e) {
            try {
                checkObjectOwnership(admission, cleanupPrefix);
            } catch (RuntimeException ownershipError) {
                e.addSuppressed(ownershipError);
            }
            throw e;
        }
        checkObjectOwnership(admission, cleanupPrefix);
        return result;
    }

    private void checkObjectOwnership(UploadAdmission admission, String cleanupPrefix) {
        if (quotaStore.markObjectKey(admission.getRecordId(), admission.getAttempt(), cleanupPrefix)) {
            return;
        }
        // The expired attempt can no longer settle, so deleting its private prefix is safe.
        try {
            cosManager.deleteObjectsByPrefix(cleanupPrefix);
        } catch (RuntimeException e) {
            log.warn("清理晚到的上传对象失败 recordId={}, attempt={}",
                    admission.getRecordId(), admission.getAttempt(), e);
        }
        throw conflict("上传预占已失效，请重试");
    }

    // ───────────────────────── 内部流程 ─────────────────────────

    private void validateRequest(UploadAdmissionRequest request) {
        if (request == null || request.getUserId() == null || request.getOperation() == null
                || !StringUtils.hasText(request.getResourceType())) {
            throw new UploadAdmissionException(HttpStatus.BAD_REQUEST, ErrorCode.PARAMS_ERROR,
                    "上传准入参数缺失", null);
        }
    }

    private UploadAdmission reserve(UploadReserveCommand command, UploadAdmissionRequest request) {
        try {
            UploadReserveOutcome outcome = quotaStore.reserve(command);
            return resolveOutcome(outcome, request, command, true);
        } catch (UploadQuotaExceededException e) {
            throw quotaExceeded(request, e);
        } catch (UploadAdmissionException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("上传额度存储不可用", e);
            throw new UploadAdmissionException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE,
                    "上传额度服务暂不可用，请稍后重试", null);
        }
    }

    private UploadAdmission resolveOutcome(UploadReserveOutcome outcome, UploadAdmissionRequest request,
                                           UploadReserveCommand command, boolean allowReacquire) {
        UploadRequestRecord record = outcome.getRecord();
        if (record == null) {
            throw conflict("上传请求状态异常，请稍后重试");
        }
        if (outcome.isCreated()) {
            return UploadAdmission.active(record);
        }
        if (!sameBinding(record, request, command)) {
            throw conflict("同一上传请求 ID 不能用于不同的目标或文件");
        }
        if (UploadQuotaStore.STATUS_SETTLED.equals(record.getStatus())) {
            return UploadAdmission.completed(record.getResourceId(), record.getRequestId());
        }
        if (UploadQuotaStore.STATUS_RESERVED.equals(record.getStatus())
                || UploadQuotaStore.STATUS_CLEANUP_PENDING.equals(record.getStatus())) {
            throw conflict("相同上传请求正在处理或清理，请稍后重试");
        }
        if (UploadQuotaStore.STATUS_RELEASED.equals(record.getStatus()) && allowReacquire) {
            UploadReserveOutcome again = quotaStore.reacquire(record.getId(), command);
            if (again.isCreated()) {
                return UploadAdmission.active(again.getRecord());
            }
            return resolveOutcome(again, request, command, false);
        }
        throw conflict("上传请求状态异常，请稍后重试");
    }

    private boolean sameBinding(UploadRequestRecord record, UploadAdmissionRequest request,
                                UploadReserveCommand command) {
        return Objects.equals(record.getResourceType(), request.getResourceType())
                && record.getOperation() == request.getOperation()
                && Objects.equals(record.getTargetId(), request.getTargetId())
                && Objects.equals(record.getSpaceId(), request.getSpaceId())
                && Objects.equals(record.getFingerprint(), command.getFingerprint())
                && (record.getSharedSubmission() == null
                        ? record.isSiteCountReserved() == command.isSiteCountUsage()
                        : record.getSharedSubmission() == command.isSharedSubmission());
    }



    private void checkRateLimit(UploadAdmissionRequest request) {
        if (!properties.getRateLimit().isEnabled()) {
            return;
        }
        try {
            boolean userAllowed = rateLimitUtils.checkAllowed(
                    "aiZhiKu:upload:rate:user:" + request.getUserId(),
                    properties.getRateLimit().getUserLimit(),
                    properties.getRateLimit().getWindowSeconds());
            if (!userAllowed) {
                throw rateLimited(request);
            }
            String ip = StringUtils.hasText(request.getClientIp()) ? request.getClientIp() : "unknown";
            boolean ipAllowed = rateLimitUtils.checkAllowed(
                    "aiZhiKu:upload:rate:ip:" + ip,
                    properties.getRateLimit().getIpLimit(),
                    properties.getRateLimit().getWindowSeconds());
            if (!ipAllowed) {
                throw rateLimited(request);
            }
        } catch (UploadAdmissionException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("上传频控不可用", e);
            throw new UploadAdmissionException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE,
                    "上传频控服务暂不可用，请稍后重试", null);
        }
    }

    private void checkEntitlement(UploadAdmissionRequest request) {
        String resourceType = request.getResourceType();
        if (ResourceTypeEnum.PICTURE.getValue().equals(resourceType)) {
            if (!properties.isPictureEnabled()) {
                throw closed("图片");
            }
        } else if (ResourceTypeEnum.DOCUMENT.getValue().equals(resourceType)) {
            if (!properties.isDocumentEnabled()) {
                throw closed("文档");
            }
        } else if (ResourceTypeEnum.VIDEO.getValue().equals(resourceType)) {
            if (!properties.isVideoEnabled()) {
                throw closed("视频");
            }
            boolean invited = properties.getVideo().getInvitedUserIds().contains(request.getUserId());
            if (properties.getVideo().isInviteOnly() && !request.isAdmin() && !invited) {
                throw new UploadAdmissionException(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN_ERROR,
                        "视频投稿首发仅对受邀用户开放", null);
            }
        } else {
            throw new UploadAdmissionException(HttpStatus.BAD_REQUEST, ErrorCode.PARAMS_ERROR,
                    "未知资源类型: " + resourceType, null);
        }
        boolean urlImport = request.getOperation() == UploadOperationEnum.URL
                || request.getOperation() == UploadOperationEnum.BATCH_ITEM;
        if (urlImport && properties.isUrlImportAdminOnly() && !request.isAdmin()) {
            throw new UploadAdmissionException(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN_ERROR,
                    "URL 导图首发仅管理员可用", null);
        }
    }

    private void checkContent(UploadAdmissionRequest request) {
        if (request.getOperation() == UploadOperationEnum.EDIT_TO_SHARED
                || request.getOperation() == UploadOperationEnum.CREDENTIAL) {
            return;
        }
        if (request.getOperation() == UploadOperationEnum.URL
                || request.getOperation() == UploadOperationEnum.BATCH_ITEM) {
            String source = request.getFingerprintSource();
            if (source == null || (!source.startsWith("http://") && !source.startsWith("https://"))) {
                throw new UploadAdmissionException(HttpStatus.BAD_REQUEST, ErrorCode.PARAMS_ERROR,
                        "图片链接不合法", null);
            }
            return;
        }
        MultipartFile file = request.getFile();
        if (file == null || file.isEmpty()) {
            throw new UploadAdmissionException(HttpStatus.BAD_REQUEST, ErrorCode.PARAMS_ERROR,
                    "文件不能为空", null);
        }
        String resourceType = request.getResourceType();
        long size = file.getSize();
        if (ResourceTypeEnum.PICTURE.getValue().equals(resourceType)) {
            checkSize(request, size, properties.getLimits().getPictureMaxBytes(), "图片");
            checkSuffix(request, FileConstant.PIC_TYPE_LIST, "图片");
        } else if (ResourceTypeEnum.DOCUMENT.getValue().equals(resourceType)) {
            checkSize(request, size, properties.getLimits().getDocumentMaxBytes(), "文档");
            checkSuffix(request, properties.getLimits().getDocumentAllowedFormats(), "文档");
        } else if (ResourceTypeEnum.VIDEO.getValue().equals(resourceType)) {
            checkSize(request, size, properties.getLimits().getVideoMaxBytes(), "视频");
            String suffix = suffixOf(request.getFileName() == null
                    ? file.getOriginalFilename() : request.getFileName());
            if (!"mp4".equals(suffix)) {
                throw tooLarge(resourceType, "format", "视频首发仅支持 MP4 格式");
            }
            checkDuration(request);
        }
    }

    private void checkSize(UploadAdmissionRequest request, long size, long maxBytes, String label) {
        if (size > maxBytes) {
            throw tooLarge(request.getResourceType(), "size",
                    label + "大小不能超过 " + humanBytes(maxBytes) + "（当前 " + humanBytes(size) + "）");
        }
    }

    private void checkSuffix(UploadAdmissionRequest request, List<String> allowedFormats, String label) {
        String suffix = suffixOf(request.getFileName());
        boolean matched = suffix != null && allowedFormats.stream()
                .anyMatch(allowed -> allowed != null && allowed.equalsIgnoreCase(suffix));
        if (!matched) {
            throw tooLarge(request.getResourceType(), "format",
                    label + "格式不支持，首发仅允许 " + allowedFormats);
        }
    }

    private void checkDuration(UploadAdmissionRequest request) {
        if (!properties.getVideo().isDurationCheckEnabled()) {
            log.warn("视频时长校验已关闭（upload-admission.video.duration-check-enabled=false）");
            return;
        }
        Long seconds;
        try {
            seconds = videoDurationProber.probeSeconds(request.getFile());
        } catch (UploadAdmissionException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("视频时长探测失败", e);
            throw tooLarge(request.getResourceType(), "duration", "无法核实视频时长，已退回");
        }
        int maxSeconds = properties.getLimits().getVideoMaxDurationSeconds();
        if (seconds == null || seconds <= 0 || seconds > maxSeconds) {
            throw tooLarge(request.getResourceType(), "duration",
                    "视频时长超过 " + maxSeconds + " 秒或无法识别");
        }
    }

    private long resolveReservedBytes(UploadAdmissionRequest request) {
        if (request.getOperation() == UploadOperationEnum.EDIT_TO_SHARED) {
            return 0L;
        }
        if (request.getOperation() == UploadOperationEnum.URL
                || request.getOperation() == UploadOperationEnum.BATCH_ITEM) {
            return properties.getLimits().getPictureMaxBytes();
        }
        long declared = request.getDeclaredBytes();
        if (declared <= 0 && request.getFile() != null) {
            declared = request.getFile().getSize();
        }
        return Math.max(0L, declared);
    }

    private int dailyCountLimit(String resourceType) {
        if (ResourceTypeEnum.PICTURE.getValue().equals(resourceType)) {
            return properties.getDaily().getPictureCount();
        }
        if (ResourceTypeEnum.DOCUMENT.getValue().equals(resourceType)) {
            return properties.getDaily().getDocumentCount();
        }
        if (ResourceTypeEnum.VIDEO.getValue().equals(resourceType)) {
            return properties.getDaily().getVideoCount();
        }
        return 0;
    }

    private int siteApplicationLimit(String resourceType) {
        if (ResourceTypeEnum.DOCUMENT.getValue().equals(resourceType)) {
            return properties.getDaily().getSiteDocumentApplications();
        }
        if (ResourceTypeEnum.VIDEO.getValue().equals(resourceType)) {
            return properties.getDaily().getSiteVideoApplications();
        }
        return 0;
    }

    private boolean isPublicApplicationType(String resourceType) {
        return ResourceTypeEnum.DOCUMENT.getValue().equals(resourceType)
                || ResourceTypeEnum.VIDEO.getValue().equals(resourceType);
    }

    // ───────────────────────── 异常构造 ─────────────────────────

    private UploadAdmissionException closed(String label) {
        return new UploadAdmissionException(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN_ERROR,
                label + "投稿暂未开放", null);
    }

    private UploadAdmissionException conflict(String message) {
        return new UploadAdmissionException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, message, null);
    }

    private UploadAdmissionException tooLarge(String resourceType, String limitType, String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("resourceType", resourceType);
        data.put("limitType", limitType);
        return new UploadAdmissionException(HttpStatus.PAYLOAD_TOO_LARGE,
                ErrorCode.PAYLOAD_TOO_LARGE, message, data);
    }

    private UploadAdmissionException rateLimited(UploadAdmissionRequest request) {
        int window = properties.getRateLimit().getWindowSeconds();
        LocalDateTime reset = LocalDateTime.now(clock).plusSeconds(window);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("resourceType", request.getResourceType());
        data.put("remaining", 0);
        data.put("retryAfterSeconds", window);
        data.put("resetAt", reset.atZone(clock.getZone()).toOffsetDateTime().toString());
        String message = String.format("上传过于频繁（每账号每 %d 秒最多 %d 次），请 %d 秒后重试",
                window, properties.getRateLimit().getUserLimit(), window);
        return new UploadAdmissionException(HttpStatus.TOO_MANY_REQUESTS,
                ErrorCode.TOO_MANY_REQUESTS, message, data);
    }

    private UploadAdmissionException quotaExceeded(UploadAdmissionRequest request,
                                                   UploadQuotaExceededException cause) {
        long remaining = Math.max(0L, cause.getRemaining());
        LocalDateTime reset = LocalDate.now(clock).plusDays(1).atStartOfDay();
        long retryAfter = Math.max(1L, Duration.between(LocalDateTime.now(clock), reset).getSeconds());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("resourceType", request.getResourceType());
        data.put("remaining", remaining);
        data.put("resetAt", reset.atZone(clock.getZone()).toOffsetDateTime().toString());
        data.put("retryAfterSeconds", retryAfter);
        data.put("limitType", cause.getDimension());

        String label = typeLabel(request.getResourceType());
        String message;
        if (UploadQuotaStore.DIM_SITE_BYTES.equals(cause.getDimension())) {
            message = String.format("全站每日上传容量已用完（剩余 %s），额度将于 %s 重置（北京时间）",
                    humanBytes(remaining), reset.format(RESET_TIME_FORMAT));
        } else if (UploadQuotaStore.DIM_SITE_COUNT.equals(cause.getDimension())) {
            message = String.format("%s公开申请额度已用完（剩余 %d 份），额度将于 %s 重置（北京时间）",
                    label, remaining, reset.format(RESET_TIME_FORMAT));
        } else {
            message = String.format("%s今日上传额度已用完（剩余 %d 份），额度将于 %s 重置（北京时间）",
                    label, remaining, reset.format(RESET_TIME_FORMAT));
        }
        return new UploadAdmissionException(HttpStatus.TOO_MANY_REQUESTS,
                ErrorCode.TOO_MANY_REQUESTS, message, data);
    }

    // ───────────────────────── 工具 ─────────────────────────

    private static String suffixOf(String fileName) {
        if (!StringUtils.hasText(fileName) || !fileName.contains(".")) {
            return null;
        }
        return fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 判断本次上传是否会以 shared 可见性进入公开审批（决定是否占用全站公开申请额度）。
     *
     * <p>请求未显式指定可见性时：公共库（spaceId=null）默认 shared，
     * 私有/团队空间默认 private/team。
     */
    public static boolean isSharedSubmission(String visibility, Long spaceId) {
        if (StringUtils.hasText(visibility)) {
            return ResourceVisibilityEnum.SHARED.getValue().equals(visibility);
        }
        return spaceId == null;
    }

    private static String typeLabel(String resourceType) {
        if (ResourceTypeEnum.PICTURE.getValue().equals(resourceType)) {
            return "图片";
        }
        if (ResourceTypeEnum.DOCUMENT.getValue().equals(resourceType)) {
            return "文档";
        }
        if (ResourceTypeEnum.VIDEO.getValue().equals(resourceType)) {
            return "视频";
        }
        return resourceType;
    }

    private static String humanBytes(long bytes) {
        if (bytes >= 1024L * 1024L && bytes % (1024L * 1024L) == 0) {
            return (bytes / 1024L / 1024L) + " MiB";
        }
        if (bytes >= 1024L && bytes % 1024L == 0) {
            return (bytes / 1024L) + " KiB";
        }
        return bytes + " B";
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
