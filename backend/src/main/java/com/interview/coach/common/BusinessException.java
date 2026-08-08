package com.interview.coach.common;

/**
 * 业务异常：表示用户操作层面的可预期错误（如参数非法、资源不存在、权限不足）。
 * 这类异常的消息可以安全地返回给前端展示。
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }

    public BusinessException(String message, Throwable cause) {
        super(message, cause);
    }
}