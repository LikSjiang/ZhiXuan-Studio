package com.zhixuan.studio.api.auth.dto;

import com.zhixuan.studio.api.auth.model.AuthenticatedUser;
import com.zhixuan.studio.api.auth.model.Session;
import com.zhixuan.studio.api.auth.model.SessionIssued;

import java.time.Instant;
import java.util.UUID;

public final class AuthResponses {

    private AuthResponses() {
    }

    public record SessionResponse(
            UUID userId,
            String displayName,
            String csrfTokenHint,
            Instant expiresAt,
            Instant absoluteExpiresAt
    ) {
        public static SessionResponse from(AuthenticatedUser user) {
            Session session = user.session();
            String hint = session.csrfToken().substring(0, 8);
            return new SessionResponse(user.userId(), user.displayName(), hint,
                    session.idleExpiresAt(), session.absoluteExpiresAt());
        }

        public static SessionResponse from(SessionIssued issued) {
            Session session = issued.session();
            String hint = session.csrfToken().substring(0, 8);
            return new SessionResponse(issued.userId(), issued.displayName(), hint,
                    session.idleExpiresAt(), session.absoluteExpiresAt());
        }
    }

    public record DeviceResponse(
            UUID deviceId,
            String name,
            Instant createdAt,
            Instant lastSeenAt,
            boolean current,
            String userAgent
    ) {
        public static DeviceResponse from(Session session, String currentSessionId) {
            return new DeviceResponse(session.deviceId(), session.deviceName(), session.createdAt(),
                    session.lastSeenAt(), session.id().equals(currentSessionId), session.userAgent());
        }
    }

    public record DeviceList(java.util.List<DeviceResponse> items) {
    }
}
