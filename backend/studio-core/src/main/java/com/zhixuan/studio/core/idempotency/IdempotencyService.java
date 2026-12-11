package com.zhixuan.studio.core.idempotency;

import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.core.jdbc.JdbcTime;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.sql.Types;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Service
public class IdempotencyService {

    private final JdbcClient jdbcClient;

    public IdempotencyService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Optional<StoredResponse> replayOrReserve(UUID workspaceId, UUID key, String requestHash) {
        jdbcClient.sql("""
                        delete from idempotency_record
                        where workspace_id = :workspaceId and idempotency_key = :key and expires_at < now()
                        """)
                .param("workspaceId", workspaceId)
                .param("key", key)
                .update();
        StoredRow row = find(workspaceId, key);
        if (row == null) {
            jdbcClient.sql("""
                            insert into idempotency_record
                                (workspace_id, idempotency_key, request_hash, expires_at)
                            values (:workspaceId, :key, :requestHash, :expiresAt)
                            on conflict (workspace_id, idempotency_key) do nothing
                            """)
                    .param("workspaceId", workspaceId)
                    .param("key", key)
                    .param("requestHash", requestHash)
                    .param("expiresAt", JdbcTime.utc(Instant.now().plus(24, ChronoUnit.HOURS)))
                    .update();
            row = find(workspaceId, key);
            if (row == null || row.responseStatus() == null) {
                return Optional.empty();
            }
        }
        if (row == null) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                    "Idempotency key could not be reserved", true);
        }
        if (!row.requestHash().equals(requestHash)) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.IDEMPOTENCY_PAYLOAD_MISMATCH,
                    "Idempotency-Key was already used with a different payload");
        }
        if (row.responseStatus() == null) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                    "Idempotency-Key is still being processed", true);
        }
        return Optional.of(new StoredResponse(row.responseStatus(), row.responseBody()));
    }

    public void complete(UUID workspaceId, UUID key, int status, String body) {
        jdbcClient.sql("""
                        update idempotency_record
                        set response_status = :status, response_body = :body::jsonb
                        where workspace_id = :workspaceId and idempotency_key = :key
                        """)
                .param("status", status)
                .param("body", body, Types.VARCHAR)
                .param("workspaceId", workspaceId)
                .param("key", key)
                .update();
    }

    public void purgeExpired() {
        jdbcClient.sql("delete from idempotency_record where expires_at < now()").update();
    }

    private StoredRow find(UUID workspaceId, UUID key) {
        return jdbcClient.sql("""
                        select request_hash, response_status, response_body::text as response_body
                        from idempotency_record
                        where workspace_id = :workspaceId and idempotency_key = :key and expires_at > now()
                        """)
                .param("workspaceId", workspaceId)
                .param("key", key)
                .query((rs, rowNum) -> new StoredRow(
                        rs.getString("request_hash"),
                        rs.getObject("response_status", Integer.class),
                        rs.getString("response_body")))
                .optional()
                .orElse(null);
    }

    public record StoredResponse(int status, String body) {
    }

    private record StoredRow(String requestHash, Integer responseStatus, String responseBody) {
    }
}
