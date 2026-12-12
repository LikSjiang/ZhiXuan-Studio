package com.zhixuan.studio.api.auth.repository;

import com.zhixuan.studio.api.auth.model.Session;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SessionRepository {

    void create(Session session, byte[] tokenHash);

    Optional<Session> findByTokenHash(byte[] tokenHash);

    List<Session> findByUser(UUID userId);

    void updateActivity(UUID sessionId, Instant lastSeenAt, Instant idleExpiresAt);

    void deleteById(UUID sessionId);

    void deleteByTokenHash(byte[] tokenHash);

    void deleteByDevice(UUID userId, UUID deviceId);
}
