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
            UUID authorId,
            UUID userId,
            String displayName,
            UUID deviceId,
            String csrfTokenHint,
            Instant idleExpiresAt,
            Instant expiresAt,
            Instant absoluteExpiresAt
    ) {
        public static SessionResponse from(AuthenticatedUser user, String csrfCookieToken) {
            Session session = user.session();
            return response(user.userId(), user.displayName(), session, csrfCookieToken);
        }

        public static SessionResponse from(SessionIssued issued) {
            return response(issued.userId(), issued.displayName(), issued.session(), issued.csrfToken());
        }

        private static SessionResponse response(UUID authorId, String displayName, Session session,
                                                String csrfToken) {
            return new SessionResponse(authorId, authorId, displayName, session.id(), hint(csrfToken),
                    session.idleExpiresAt(), session.idleExpiresAt(), session.absoluteExpiresAt());
        }

        private static String hint(String csrfToken) {
            if (csrfToken == null || csrfToken.isBlank()) {
                return "********";
            }
            return csrfToken.substring(0, Math.min(8, csrfToken.length()));
        }
    }

    public record DeviceResponse(
            UUID deviceId,
            String deviceName,
            String name,
            boolean current,
            String userAgentSummary,
            String userAgent,
            Instant createdAt,
            Instant lastSeenAt,
            Instant idleExpiresAt
    ) {
        public static DeviceResponse from(Session session, UUID currentSessionId) {
            String summary = summary(session.userAgent());
            return new DeviceResponse(session.id(), session.deviceName(), session.deviceName(),
                    session.id().equals(currentSessionId), summary, session.userAgent(),
                    session.createdAt(), session.lastSeenAt(), session.idleExpiresAt());
        }
    }

    public record DeviceList(java.util.List<DeviceResponse> items) {
    }

    private static String summary(String userAgent) {
        if (userAgent == null) {
            return null;
        }
        return userAgent.length() > 160 ? userAgent.substring(0, 160) : userAgent;
    }
}
