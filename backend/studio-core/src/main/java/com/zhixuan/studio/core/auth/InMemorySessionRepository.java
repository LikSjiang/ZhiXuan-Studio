package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.api.auth.model.Session;
import com.zhixuan.studio.api.auth.repository.SessionRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Legacy in-memory adapter retained only as a reference implementation.
 * Production sessions use {@link JdbcSessionRepository}.
 */
@Deprecated
public class InMemorySessionRepository implements SessionRepository {

    private final ConcurrentHashMap<UUID, Session> sessions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, UUID> byTokenHash = new ConcurrentHashMap<>();

    @Override
    public void create(Session session, byte[] tokenHash) {
        sessions.put(session.id(), session);
        byTokenHash.put(key(tokenHash), session.id());
    }

    @Override
    public Optional<Session> findByTokenHash(byte[] tokenHash) {
        UUID id = byTokenHash.get(key(tokenHash));
        return id == null ? Optional.empty() : Optional.ofNullable(sessions.get(id));
    }

    @Override
    public List<Session> findByUser(UUID userId) {
        return sessions.values().stream().filter(session -> session.userId().equals(userId)).toList();
    }

    @Override
    public void updateActivity(UUID sessionId, Instant lastSeenAt, Instant idleExpiresAt) {
        sessions.computeIfPresent(sessionId, (id, session) -> session.withActivity(lastSeenAt, idleExpiresAt));
    }

    @Override
    public void deleteById(UUID sessionId) {
        Session removed = sessions.remove(sessionId);
        if (removed != null) {
            byTokenHash.entrySet().removeIf(entry -> entry.getValue().equals(sessionId));
        }
    }

    @Override
    public void deleteByTokenHash(byte[] tokenHash) {
        UUID id = byTokenHash.remove(key(tokenHash));
        if (id != null) {
            sessions.remove(id);
        }
    }

    @Override
    public void deleteByDevice(UUID userId, UUID deviceId) {
        Session session = sessions.get(deviceId);
        if (session != null && session.userId().equals(userId)) {
            deleteById(deviceId);
        }
    }

    private static String key(byte[] bytes) {
        return java.util.Base64.getEncoder().encodeToString(bytes);
    }
}
