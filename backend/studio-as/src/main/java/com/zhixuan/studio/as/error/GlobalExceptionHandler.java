package com.zhixuan.studio.as.error;

import com.zhixuan.studio.as.web.RequestIds;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.common.error.ErrorEnvelope;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorEnvelope> handleApi(ApiException ex, HttpServletRequest request) {
        String requestId = RequestIds.of(request);
        ErrorEnvelope envelope = ex.retryable()
                ? ErrorEnvelope.retryable(ex.code(), ex.getMessage(), requestId, ex.details())
                : ErrorEnvelope.of(ex.code(), ex.getMessage(), requestId, ex.details());
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(ex.status())
                .contentType(MediaType.APPLICATION_JSON)
                .header(RequestIds.HEADER, requestId);
        if (ex.status() == HttpStatus.TOO_MANY_REQUESTS) {
            builder.header("Retry-After", "60");
        }
        return builder.body(envelope);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorEnvelope> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ErrorEnvelope.Detail> details = ex.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> new ErrorEnvelope.Detail(
                        "body." + fieldError.getField(),
                        fieldError.getDefaultMessage() == null ? "invalid" : fieldError.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest()
                .header(RequestIds.HEADER, RequestIds.of(request))
                .body(ErrorEnvelope.of(ErrorCode.VALIDATION_ERROR, "Request validation failed", RequestIds.of(request), details));
    }

    @ExceptionHandler({MissingRequestHeaderException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorEnvelope> handleBadRequest(Exception ex, HttpServletRequest request) {
        String requestId = RequestIds.of(request);
        return ResponseEntity.badRequest()
                .header(RequestIds.HEADER, requestId)
                .body(ErrorEnvelope.of(ErrorCode.VALIDATION_ERROR, "Malformed request parameter", requestId));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorEnvelope> handleNotFound(NoResourceFoundException ex, HttpServletRequest request) {
        String requestId = RequestIds.of(request);
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .header(RequestIds.HEADER, requestId)
                .body(ErrorEnvelope.of(ErrorCode.NOT_FOUND, "Resource not found", requestId));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorEnvelope> handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest request) {
        return ResponseEntity.badRequest()
                .header(RequestIds.HEADER, RequestIds.of(request))
                .body(ErrorEnvelope.of(ErrorCode.VALIDATION_ERROR, "Malformed request body", RequestIds.of(request)));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorEnvelope> handleUnexpected(Exception ex, HttpServletRequest request) {
        String requestId = RequestIds.of(request);
        log.error("Unhandled error requestId={}", requestId, ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .header(RequestIds.HEADER, requestId)
                .body(ErrorEnvelope.of(ErrorCode.INTERNAL_ERROR, "Internal error", requestId));
    }
}
