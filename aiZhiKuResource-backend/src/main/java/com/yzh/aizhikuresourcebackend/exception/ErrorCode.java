package com.yzh.aizhikuresourcebackend.exception;

import lombok.Getter;

/**
 * 自定义错误码
 * 枚举
 *
 * @author yzh
 */
@Getter
public enum ErrorCode {

    SUCCESS(0, "ok"),
    PARAMS_ERROR(40000, "请求参数错误"),
    NOT_LOGIN_ERROR(40100, "未登录"),
    NO_AUTH_ERROR(40101, "无权限"),

    FORBIDDEN_ERROR(40300, "禁止访问"),
    CREDENTIAL_NOT_FOUND(40301, "凭证未注册"),

    NOT_FOUND_ERROR(40400, "请求数据不存在"),

    CONFLICT(40900, "上传请求冲突"),
    PAYLOAD_TOO_LARGE(41300, "上传内容超出限制"),
    TOO_MANY_REQUESTS(42900, "超出额度或频率限制"),
    SYSTEM_ERROR(50000, "系统内部异常"),
    OPERATION_ERROR(50001, "操作失败"),
    SERVICE_UNAVAILABLE(50300, "服务暂不可用");

    /**
     * 状态码
     */
    private final int code;

    /**
     * 信息
     */
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}