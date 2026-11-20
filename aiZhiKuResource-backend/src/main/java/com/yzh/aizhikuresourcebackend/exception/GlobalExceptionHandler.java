package com.yzh.aizhikuresourcebackend.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * 作为 Spring Boot 应用的“安全网”，统一捕获 Web 层抛出的各类异常，
 * 记录日志，并返回标准化、用户友好的错误响应，
 * 从而提升系统健壮性、安全性和可维护性。
 *
 * @author yzh
 */
/*环绕切面*/
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    /**
     * 上传准入异常：使用真实 HTTP 状态码（429/403/413/503/409）。
     * 与 BusinessException 的“HTTP 200 + BaseResponse”保持独立，不影响既有接口。
     */
    @ExceptionHandler(UploadAdmissionException.class)
    public ResponseEntity<BaseResponse<?>> uploadAdmissionExceptionHandler(UploadAdmissionException e) {
        log.warn("UploadAdmissionException status={}, message={}",
                e.getHttpStatus().value(), e.getMessage());
        BaseResponse<?> body = new BaseResponse<>(e.getCode(), e.getData(), e.getMessage());
        return ResponseEntity.status(e.getHttpStatus()).body(body);
    }

    /**
     * Spring multipart 超限：统一返回 413，避免被 RuntimeException 兜底成 500。
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<BaseResponse<?>> maxUploadSizeExceededExceptionHandler(MaxUploadSizeExceededException e) {
        log.warn("MaxUploadSizeExceededException: {}", e.getMessage());
        BaseResponse<?> body = ResultUtils.error(ErrorCode.PAYLOAD_TOO_LARGE,
                "上传文件超过服务器允许的最大大小");
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(body);
    }

    @ExceptionHandler(BusinessException.class)
    public BaseResponse<?> businessExceptionHandler(BusinessException e) {
        log.error("BusinessException", e);
        return ResultUtils.error(e.getCode(), e.getMessage());
    }

    // 数据库锁冲突兜底：1205 等锁超时 / 1213 死锁（NOWAIT 的 3572 已在 WorkflowServiceImpl.approve 本地翻译）
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public BaseResponse<?> pessimisticLockingFailureExceptionHandler(PessimisticLockingFailureException e) {
        log.warn("PessimisticLockingFailureException（数据库锁冲突，多为并发操作）", e);
        return ResultUtils.error(ErrorCode.OPERATION_ERROR, "数据正在被其他请求处理,请稍后重试");
    }

    @ExceptionHandler(RuntimeException.class)
    public BaseResponse<?> runtimeExceptionHandler(RuntimeException e) {
        log.error("RuntimeException", e);
        return ResultUtils.error(ErrorCode.SYSTEM_ERROR, "系统错误");
    }

    // Sa-Token 鉴权异常===
    @ExceptionHandler(NotLoginException.class)
    public BaseResponse<?> notLoginException(NotLoginException e) {
        log.error("NotLoginException", e);
        return ResultUtils.error(ErrorCode.NOT_LOGIN_ERROR, e.getMessage());
    }

    @ExceptionHandler(NotPermissionException.class)
    public BaseResponse<?> notPermissionExceptionHandler(NotPermissionException e) {
        log.error("NotPermissionException", e);
        return ResultUtils.error(ErrorCode.NO_AUTH_ERROR, e.getMessage());
    }
    // Sa-Token 鉴权异常===
}