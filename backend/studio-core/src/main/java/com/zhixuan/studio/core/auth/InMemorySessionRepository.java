package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.api.auth.model.Session;
import com.zhixuan.studio.api.auth.repository.SessionRepository;

import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// Sessions are memory-only for now: a restart forces re-login (fail closed).
// Swap for a PostgreSQL-backed adapter (encrypted token hash + device metadata) before multi-instance deploys.
@Repository
public class InMemorySessionRepository implements SessionRepository {

    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();

    @Override
    public void save(Session session) {
        sessions.put(session.id(), session);
    }

    @Override
    public Optional<Session> find(String sessionId) {
        return Optional.ofNullable(sessions.get(sessionId));
    }

    @Override
    public List<Session> findByUser(UUID userId) {
        return sessions.values().stream().filter(session -> session.userId().equals(userId)).toList();
    }

    @Override
    public void delete(String sessionId) {
        sessions.remove(sessionId);
    }

    @Override
    public void deleteByDevice(UUID userId, UUID deviceId) {
        sessions.values().removeIf(session -> session.userId().equals(userId) && session.deviceId().equals(deviceId));
    }
}
