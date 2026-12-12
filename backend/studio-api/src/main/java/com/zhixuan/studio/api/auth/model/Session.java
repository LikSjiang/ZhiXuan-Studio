package com.zhixuan.studio.api.auth.model;

import java.time.Instant;
import java.util.UUID;

public record Session(
        UUID id,
        UUID userId,
        String deviceName,
        String userAgent,
        byte[] csrfTokenHash,
        Instant createdAt,
        Instant lastSeenAt,
        Instant idleExpiresAt,
        Instant absoluteExpiresAt
) {

    public boolean isExpired(Instant now) {
        return !now.isBefore(idleExpiresAt) || !now.isBefore(absoluteExpiresAt);
    }

    public Session withActivity(Instant seenAt, Instant newIdleExpiresAt) {
        return new Session(id, userId, deviceName, userAgent, csrfTokenHash,
                createdAt, seenAt, newIdleExpiresAt, absoluteExpiresAt);
    }
}
