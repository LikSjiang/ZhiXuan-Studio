package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.api.auth.model.AuthorAccount;
import com.zhixuan.studio.api.auth.model.Session;
import com.zhixuan.studio.api.auth.repository.SessionRepository;
import com.zhixuan.studio.common.error.ApiException;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Component
public class SessionManager {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SessionRepository sessions;
    private final AuthProperties properties;
    private final Clock clock;

    public SessionManager(SessionRepository sessions, AuthProperties properties, Clock clock) {
        this.sessions = sessions;
        this.properties = properties;
        this.clock = clock;
    }

    public Session create(AuthorAccount account, String deviceName, String userAgent, Instant now) {
        Session session = new Session(
                randomToken(),
                UUID.randomUUID(),
                account.id(),
                safeDeviceName(deviceName),
                userAgent,
                account.passwordHash(),
                now,
                now,
                now.plus(properties.idleTimeout()),
                now.plus(properties.absoluteTimeout()),
                randomToken()
        );
        sessions.save(session);
        return session;
    }

    public Session authenticate(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw ApiException.unauthenticated();
        }
        Session session = sessions.find(sessionId).orElseThrow(ApiException::unauthenticated);
        Instant now = clock.instant();
        if (session.isExpired(now)) {
            sessions.delete(session.id());
            throw ApiException.unauthenticated();
        }
        Instant idleDeadline = now.plus(properties.idleTimeout());
        Session refreshed = session.withActivity(now,
                idleDeadline.isAfter(session.absoluteExpiresAt()) ? session.absoluteExpiresAt() : idleDeadline);
        sessions.save(refreshed);
        return refreshed;
    }

    public List<Session> list(UUID userId) {
        Instant now = clock.instant();
        return sessions.findByUser(userId).stream()
                .filter(session -> !session.isExpired(now))
                .sorted(Comparator.comparing(Session::lastSeenAt).reversed())
                .toList();
    }

    public void revoke(UUID userId, UUID deviceId) {
        boolean owned = list(userId).stream().anyMatch(session -> session.deviceId().equals(deviceId));
        if (!owned) {
            throw ApiException.notFound();
        }
        sessions.deleteByDevice(userId, deviceId);
    }

    public void logout(String sessionId) {
        if (sessionId != null) {
            sessions.delete(sessionId);
        }
    }

    private static String safeDeviceName(String deviceName) {
        String trimmed = deviceName == null ? "" : deviceName.trim();
        if (trimmed.isEmpty()) {
            return "Unnamed device";
        }
        return trimmed.length() > 128 ? trimmed.substring(0, 128) : trimmed;
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
