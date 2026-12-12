package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.api.auth.model.Session;
import com.zhixuan.studio.api.auth.repository.SessionRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcSessionRepository implements SessionRepository {

    private static final String COLUMNS = """
            id, author_id, device_name, user_agent, csrf_token_hash,
            created_at, last_seen_at, idle_expires_at, absolute_expires_at
            """;

    private final JdbcClient jdbcClient;

    public JdbcSessionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void create(Session session, byte[] tokenHash) {
        jdbcClient.sql("""
                insert into auth_session (
                    id, author_id, token_hash, csrf_token_hash, device_name, user_agent,
                    created_at, last_seen_at, idle_expires_at, absolute_expires_at
                ) values (
                    :id, :authorId, :tokenHash, :csrfTokenHash, :deviceName, :userAgent,
                    :createdAt, :lastSeenAt, :idleExpiresAt, :absoluteExpiresAt
                )
                """)
                .param("id", session.id())
                .param("authorId", session.userId())
                .param("tokenHash", tokenHash)
                .param("csrfTokenHash", session.csrfTokenHash())
                .param("deviceName", session.deviceName())
                .param("userAgent", session.userAgent())
                .param("createdAt", Timestamp.from(session.createdAt()))
                .param("lastSeenAt", Timestamp.from(session.lastSeenAt()))
                .param("idleExpiresAt", Timestamp.from(session.idleExpiresAt()))
                .param("absoluteExpiresAt", Timestamp.from(session.absoluteExpiresAt()))
                .update();
    }

    @Override
    public Optional<Session> findByTokenHash(byte[] tokenHash) {
        return jdbcClient.sql("select " + COLUMNS + """
                 from auth_session
                 where token_hash = :tokenHash and revoked_at is null
                """)
                .param("tokenHash", tokenHash)
                .query(this::map)
                .optional();
    }

    @Override
    public List<Session> findByUser(UUID userId) {
        return jdbcClient.sql("select " + COLUMNS + """
                 from auth_session
                 where author_id = :userId and revoked_at is null
                 order by last_seen_at desc
                """)
                .param("userId", userId)
                .query(this::map)
                .list();
    }

    @Override
    public void updateActivity(UUID sessionId, Instant lastSeenAt, Instant idleExpiresAt) {
        jdbcClient.sql("""
                update auth_session
                   set last_seen_at = :lastSeenAt,
                       idle_expires_at = :idleExpiresAt
                 where id = :sessionId and revoked_at is null
                """)
                .param("lastSeenAt", Timestamp.from(lastSeenAt))
                .param("idleExpiresAt", Timestamp.from(idleExpiresAt))
                .param("sessionId", sessionId)
                .update();
    }

    @Override
    public void deleteById(UUID sessionId) {
        jdbcClient.sql("delete from auth_session where id = :sessionId")
                .param("sessionId", sessionId)
                .update();
    }

    @Override
    public void deleteByTokenHash(byte[] tokenHash) {
        jdbcClient.sql("delete from auth_session where token_hash = :tokenHash")
                .param("tokenHash", tokenHash)
                .update();
    }

    @Override
    public void deleteByDevice(UUID userId, UUID deviceId) {
        jdbcClient.sql("delete from auth_session where author_id = :userId and id = :deviceId")
                .param("userId", userId)
                .param("deviceId", deviceId)
                .update();
    }

    private Session map(ResultSet rs, int rowNum) throws SQLException {
        return new Session(
                rs.getObject("id", UUID.class),
                rs.getObject("author_id", UUID.class),
                rs.getString("device_name"),
                rs.getString("user_agent"),
                rs.getBytes("csrf_token_hash"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("last_seen_at").toInstant(),
                rs.getTimestamp("idle_expires_at").toInstant(),
                rs.getTimestamp("absolute_expires_at").toInstant()
        );
    }
}
