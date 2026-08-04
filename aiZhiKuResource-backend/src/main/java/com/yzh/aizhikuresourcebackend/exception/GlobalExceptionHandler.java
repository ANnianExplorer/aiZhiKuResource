package com.yzh.aizhikuresourcebackend.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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