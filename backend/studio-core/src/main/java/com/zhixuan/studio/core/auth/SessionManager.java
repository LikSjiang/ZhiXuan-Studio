package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.api.auth.model.AuthorAccount;
import com.zhixuan.studio.api.auth.model.Session;
import com.zhixuan.studio.api.auth.model.SessionCreated;
import com.zhixuan.studio.api.auth.repository.SessionRepository;
import com.zhixuan.studio.common.error.ApiException;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Component
public class SessionManager {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration ACTIVITY_WRITE_INTERVAL = Duration.ofMinutes(5);

    private final SessionRepository sessions;
    private final AuthProperties properties;
    private final Clock clock;

    public SessionManager(SessionRepository sessions, AuthProperties properties, Clock clock) {
        this.sessions = sessions;
        this.properties = properties;
        this.clock = clock;
    }

    public SessionCreated create(AuthorAccount account, String deviceName, String userAgent, Instant now) {
        String sessionToken = randomToken();
        String csrfToken = randomToken();
        Session session = new Session(
                UUID.randomUUID(),
                account.id(),
                safeDeviceName(deviceName),
                safeUserAgent(userAgent),
                TokenDigests.sha256(csrfToken),
                now,
                now,
                now.plus(properties.idleTimeout()),
                now.plus(properties.absoluteTimeout())
        );
        sessions.create(session, TokenDigests.sha256(sessionToken));
        return new SessionCreated(session, sessionToken, csrfToken);
    }

    public Session authenticate(String sessionToken) {
        if (sessionToken == null || sessionToken.isBlank()) {
            throw ApiException.unauthenticated();
        }
        Session session = sessions.findByTokenHash(TokenDigests.sha256(sessionToken))
                .orElseThrow(ApiException::unauthenticated);
        Instant now = clock.instant();
        if (session.isExpired(now)) {
            sessions.deleteById(session.id());
            throw ApiException.unauthenticated();
        }
        if (now.isBefore(session.lastSeenAt().plus(ACTIVITY_WRITE_INTERVAL))) {
            return session;
        }
        Instant idleDeadline = now.plus(properties.idleTimeout());
        Instant refreshedIdle = idleDeadline.isAfter(session.absoluteExpiresAt())
                ? session.absoluteExpiresAt()
                : idleDeadline;
        sessions.updateActivity(session.id(), now, refreshedIdle);
        return session.withActivity(now, refreshedIdle);
    }

    public List<Session> list(UUID userId) {
        Instant now = clock.instant();
        return sessions.findByUser(userId).stream()
                .filter(session -> !session.isExpired(now))
                .sorted(Comparator.comparing(Session::lastSeenAt).reversed())
                .toList();
    }

    public void revoke(UUID userId, UUID deviceId) {
        boolean owned = list(userId).stream().anyMatch(session -> session.id().equals(deviceId));
        if (!owned) {
            throw ApiException.notFound();
        }
        sessions.deleteByDevice(userId, deviceId);
    }

    public void logout(String sessionToken) {
        if (sessionToken != null && !sessionToken.isBlank()) {
            sessions.deleteByTokenHash(TokenDigests.sha256(sessionToken));
        }
    }

    private static String safeDeviceName(String deviceName) {
        String trimmed = deviceName == null ? "" : deviceName.trim();
        if (trimmed.isEmpty()) {
            return "Unnamed device";
        }
        return truncate(trimmed, 128);
    }

    private static String safeUserAgent(String userAgent) {
        return userAgent == null ? null : truncate(userAgent, 512);
    }

    private static String truncate(String value, int maxLength) {
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
