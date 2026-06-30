package com.openbidagent.exception;

import lombok.Getter;

/**
 * 业务异常，用于在 service 层传递可预期的业务错误。
 */
@Getter
public class AppException extends RuntimeException {

    private final String message;
    private final int statusCode;

    public AppException(String message) {
        this(message, 500);
    }

    public AppException(String message, int statusCode) {
        super(message);
        this.message = message;
        this.statusCode = statusCode;
    }
}
