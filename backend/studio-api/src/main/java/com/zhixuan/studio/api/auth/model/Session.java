package com.zhixuan.studio.api.auth.model;

import java.time.Instant;
import java.util.UUID;

public record Session(
        String id,
        UUID deviceId,
        UUID userId,
        String deviceName,
        String userAgent,
        String passwordHash,
        Instant createdAt,
        Instant lastSeenAt,
        Instant idleExpiresAt,
        Instant absoluteExpiresAt,
        String csrfToken
) {

    public boolean isExpired(Instant now) {
        return !now.isBefore(idleExpiresAt) || !now.isBefore(absoluteExpiresAt);
    }

    public Session withActivity(Instant seenAt, Instant newIdleExpiresAt) {
        return new Session(id, deviceId, userId, deviceName, userAgent, passwordHash,
                createdAt, seenAt, newIdleExpiresAt, absoluteExpiresAt, csrfToken);
    }
}
