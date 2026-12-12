package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class IdempotencyService {

    private final IdempotencyRepository repository;
    private final JsonMapper objectMapper;

    public IdempotencyService(IdempotencyRepository repository, JsonMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public <T> T execute(UUID authorId, UUID key, String method, String path, Object request,
                         int successStatus, Supplier<T> action, Class<T> responseType) {
        String requestJson = write(request);
        byte[] requestHash = IdempotencyRepository.sha256(method + "\n" + path + "\n" + requestJson);

        if (!repository.insertPending(authorId, key, method, path, requestHash)) {
            return replay(authorId, key, method, path, requestHash, responseType);
        }

        T result = action.get();
        String responseJson = result == null ? null : write(result);
        repository.complete(authorId, key, successStatus, responseJson);
        return result;
    }

    private <T> T replay(UUID authorId, UUID key, String method, String path,
                         byte[] requestHash, Class<T> responseType) {
        IdempotencyRepository.IdempotencyRecord record = repository.find(authorId, key)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                        ErrorCode.IDEMPOTENCY_IN_PROGRESS, "Idempotency request is still pending", true));
        if (!record.method().equals(method)
                || !record.path().equals(path)
                || !Arrays.equals(record.requestHash(), requestHash)) {
            throw IdempotencyRepository.mismatch();
        }
        if (record.responseStatus() == 0) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.IDEMPOTENCY_IN_PROGRESS,
                    "Idempotency request is still pending", true);
        }
        if (record.responseBody() == null || responseType == Void.class) {
            return null;
        }
        try {
            return objectMapper.readValue(record.responseBody(), responseType);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to read idempotent response", ex);
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize idempotency payload", ex);
        }
    }
}
