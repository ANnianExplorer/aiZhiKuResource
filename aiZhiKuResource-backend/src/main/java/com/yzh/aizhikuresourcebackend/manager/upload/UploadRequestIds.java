package com.yzh.aizhikuresourcebackend.manager.upload;

import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.UploadAdmissionException;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 上传请求 ID 生成与校验。
 *
 * <p>ID 来自 HTTP 头 {@code X-Upload-Request-Id}；为空时服务端生成。
 * 批量接口在父 ID 上追加 {@code :序号} 派生子 ID。
 *
 * @author yzh
 * @since 2026/11/20
 */
public final class UploadRequestIds {

    public static final String HEADER = "X-Upload-Request-Id";

    private static final int MAX_LENGTH = 120;

    private static final Pattern ID_PATTERN = Pattern.compile("^[A-Za-z0-9._:-]{1,120}$");

    private static final String SERVER_PREFIX = "srv-";

    private UploadRequestIds() {
    }

    /**
     * 规范化客户端传入的 ID。
     *
     * @param value 原始值
     * @return 合法 ID；为空时生成服务端 ID
     */
    public static String normalize(String value) {
        if (!StringUtils.hasText(value)) {
            return serverGenerated();
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_LENGTH || !ID_PATTERN.matcher(trimmed).matches()) {
            throw new UploadAdmissionException(HttpStatus.BAD_REQUEST, ErrorCode.PARAMS_ERROR,
                    "上传请求 ID 非法（仅允许字母、数字、._:-，最长 120 字符）", null);
        }
        return trimmed;
    }

    /**
     * 批量逐项派生子 ID。
     *
     * @param base  父请求 ID
     * @param index 序号（从 0 开始）
     * @return 子 ID
     */
    public static String derive(String base, int index) {
        String normalized = normalize(base);
        String suffix = ":" + index;
        String candidate = normalized + suffix;
        if (candidate.length() > MAX_LENGTH) {
            candidate = normalized.substring(0, MAX_LENGTH - suffix.length()) + suffix;
        }
        return candidate;
    }

    /**
     * 服务端兜底生成（老客户端未携带请求头时使用）。
     */
    public static String serverGenerated() {
        return SERVER_PREFIX + UUID.randomUUID();
    }
}
