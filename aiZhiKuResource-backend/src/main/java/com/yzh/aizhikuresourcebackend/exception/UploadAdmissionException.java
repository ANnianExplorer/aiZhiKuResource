package com.yzh.aizhikuresourcebackend.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 上传准入异常：携带明确 HTTP 状态码与结构化额度详情。
 *
 * <p>与 {@link BusinessException} 的“HTTP 200 + BaseResponse”不同，
 * 本异常由 GlobalExceptionHandler 的专用 handler 转成真实 HTTP 状态：
 * 429=额度/频控、403=未获邀请或未开放、413=大小/类型/时长、503=额度存储不可用、
 * 409=同一请求 ID 绑定不同目标或文件。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Getter
public class UploadAdmissionException extends BusinessException {

    private final HttpStatus httpStatus;

    /** 结构化详情（资源类型、剩余额度、重置时间等）。 */
    private final Object data;

    public UploadAdmissionException(HttpStatus httpStatus, ErrorCode errorCode, String message, Object data) {
        super(errorCode, message);
        this.httpStatus = httpStatus;
        this.data = data;
    }
}
