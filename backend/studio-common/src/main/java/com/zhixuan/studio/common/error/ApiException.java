package com.zhixuan.studio.common.error;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final ErrorCode code;
    private final boolean retryable;
    private final Object details;

    public ApiException(HttpStatus status, ErrorCode code, String message) {
        this(status, code, message, false, null);
    }

    public ApiException(HttpStatus status, ErrorCode code, String message, boolean retryable) {
        this(status, code, message, retryable, null);
    }

    public ApiException(HttpStatus status, ErrorCode code, String message, Object details) {
        this(status, code, message, false, details);
    }

    public ApiException(HttpStatus status, ErrorCode code, String message, boolean retryable, Object details) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryable = retryable;
        this.details = details;
    }

    public HttpStatus status() {
        return status;
    }

    public ErrorCode code() {
        return code;
    }

    public boolean retryable() {
        return retryable;
    }

    public Object details() {
        return details;
    }

    public static ApiException unauthenticated() {
        return new ApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED, "Session is missing or expired");
    }

    public static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Resource not found");
    }
}
