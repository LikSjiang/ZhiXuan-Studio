package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

@Repository
public class IdempotencyRepository {

    private final JdbcClient jdbcClient;

    public IdempotencyRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public boolean insertPending(UUID authorId, UUID key, String method, String path, byte[] requestHash) {
        int inserted = jdbcClient.sql("""
                insert into idempotency_record (
                    author_id, idempotency_key, method, path, request_hash,
                    response_status, response_body, expires_at
                ) values (
                    :authorId, :idempotencyKey, :method, :path, :requestHash,
                    0, null, now() + interval '24 hours'
                )
                on conflict (author_id, idempotency_key) do nothing
                """)
                .param("authorId", authorId)
                .param("idempotencyKey", key)
                .param("method", method)
                .param("path", path)
                .param("requestHash", requestHash)
                .update();
        return inserted == 1;
    }

    public Optional<IdempotencyRecord> find(UUID authorId, UUID key) {
        return jdbcClient.sql("""
                select method, path, request_hash, response_status,
                       response_body::text as response_body
                  from idempotency_record
                 where author_id = :authorId and idempotency_key = :idempotencyKey
                """)
                .param("authorId", authorId)
                .param("idempotencyKey", key)
                .query(this::map)
                .optional();
    }

    public void complete(UUID authorId, UUID key, int responseStatus, String responseBody) {
        jdbcClient.sql("""
                update idempotency_record
                   set response_status = :responseStatus,
                       response_body = cast(:responseBody as jsonb)
                 where author_id = :authorId and idempotency_key = :idempotencyKey
                """)
                .param("responseStatus", responseStatus)
                .param("responseBody", responseBody)
                .param("authorId", authorId)
                .param("idempotencyKey", key)
                .update();
    }

    private IdempotencyRecord map(ResultSet rs, int rowNum) throws SQLException {
        return new IdempotencyRecord(
                rs.getString("method"),
                rs.getString("path"),
                rs.getBytes("request_hash"),
                rs.getInt("response_status"),
                rs.getString("response_body")
        );
    }

    public record IdempotencyRecord(
            String method,
            String path,
            byte[] requestHash,
            int responseStatus,
            String responseBody
    ) {
    }

    static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    static ApiException mismatch() {
        return new ApiException(HttpStatus.CONFLICT, ErrorCode.IDEMPOTENCY_PAYLOAD_MISMATCH,
                "Idempotency key was reused with a different request");
    }
}
