package com.zhixuan.studio.common.error;

import java.util.List;

public record ErrorEnvelope(ErrorBody error) {

    public record ErrorBody(
            ErrorCode code,
            String message,
            String requestId,
            Object details,
            Boolean retryable
    ) {
    }

    public record Detail(String path, String reason) {
    }

    public static ErrorEnvelope of(ErrorCode code, String message, String requestId) {
        return new ErrorEnvelope(new ErrorBody(code, message, requestId, null, null));
    }

    public static ErrorEnvelope of(ErrorCode code, String message, String requestId, Object details) {
        return new ErrorEnvelope(new ErrorBody(code, message, requestId, details, null));
    }

    public static ErrorEnvelope of(ErrorCode code, String message, String requestId, List<Detail> details) {
        return new ErrorEnvelope(new ErrorBody(code, message, requestId, details, null));
    }

    public static ErrorEnvelope retryable(ErrorCode code, String message, String requestId, Object details) {
        return new ErrorEnvelope(new ErrorBody(code, message, requestId, details, Boolean.TRUE));
    }

    public static ErrorEnvelope retryable(ErrorCode code, String message, String requestId) {
        return retryable(code, message, requestId, null);
    }
}
