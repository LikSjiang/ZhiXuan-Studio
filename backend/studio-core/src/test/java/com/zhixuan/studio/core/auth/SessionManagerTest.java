package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.api.auth.model.AuthorAccount;
import com.zhixuan.studio.api.auth.model.Session;
import com.zhixuan.studio.api.auth.model.SessionCreated;
import com.zhixuan.studio.api.auth.repository.SessionRepository;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SessionManagerTest {

    private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final AuthorAccount ACCOUNT = new AuthorAccount(USER_ID, "作者", "argon-hash");
    private static final Instant START = Instant.parse("2026-12-12T00:00:00Z");

    private final MutableClock clock = new MutableClock(START);
    private final FakeSessionRepository repository = new FakeSessionRepository();
    private final SessionManager manager = new SessionManager(repository, properties(), clock);

    @Test
    void createsPersistentSessionWithHashedTokens() {
        SessionCreated created = manager.create(ACCOUNT, "Chrome", "test-agent", START);

        assertThat(created.sessionToken()).isNotBlank();
        assertThat(created.csrfToken()).isNotBlank();
        assertThat(created.session().csrfTokenHash()).hasSize(32);
        assertThat(created.session().userId()).isEqualTo(USER_ID);
        assertThat(repository.findByTokenHash(TokenDigests.sha256(created.sessionToken())))
                .contains(created.session());
    }

    @Test
    void refreshesActivityAfterWriteInterval() {
        SessionCreated created = manager.create(ACCOUNT, "Chrome", "test-agent", START);
        Instant later = START.plus(Duration.ofMinutes(6));
        clock.set(later);

        Session refreshed = manager.authenticate(created.sessionToken());

        assertThat(refreshed.lastSeenAt()).isEqualTo(later);
        assertThat(refreshed.idleExpiresAt()).isEqualTo(later.plus(Duration.ofDays(7)));
        assertThat(refreshed.absoluteExpiresAt()).isEqualTo(created.session().absoluteExpiresAt());
        assertThat(repository.findByTokenHash(TokenDigests.sha256(created.sessionToken())))
                .contains(refreshed);
    }

    @Test
    void avoidsDatabaseWriteWithinActivityInterval() {
        SessionCreated created = manager.create(ACCOUNT, "Chrome", "test-agent", START);
        clock.set(START.plus(Duration.ofMinutes(2)));

        Session authenticated = manager.authenticate(created.sessionToken());

        assertThat(authenticated.lastSeenAt()).isEqualTo(START);
        assertThat(repository.findByTokenHash(TokenDigests.sha256(created.sessionToken())))
                .contains(created.session());
    }

    @Test
    void capsSlidingExpiryAtAbsoluteExpiry() {
        SessionManager longIdleManager = new SessionManager(repository,
                properties(Duration.ofDays(60), Duration.ofDays(30)), clock);
        SessionCreated created = longIdleManager.create(ACCOUNT, "Chrome", "test-agent", START);
        clock.set(created.session().absoluteExpiresAt().minus(Duration.ofHours(1)));

        Session refreshed = longIdleManager.authenticate(created.sessionToken());

        assertThat(refreshed.idleExpiresAt()).isEqualTo(created.session().absoluteExpiresAt());
    }

    @Test
    void deletesExpiredSession() {
        SessionCreated created = manager.create(ACCOUNT, "Chrome", "test-agent", START);
        clock.set(created.session().idleExpiresAt());

        assertThatThrownBy(() -> manager.authenticate(created.sessionToken()))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        assertThat(repository.findByTokenHash(TokenDigests.sha256(created.sessionToken()))).isEmpty();
    }

    @Test
    void deletesSessionAtAbsoluteExpiryEvenWithLongIdleTimeout() {
        SessionManager longIdleManager = new SessionManager(repository,
                properties(Duration.ofDays(60), Duration.ofDays(30)), clock);
        SessionCreated created = longIdleManager.create(ACCOUNT, "Chrome", "test-agent", START);
        clock.set(created.session().absoluteExpiresAt());

        assertThatThrownBy(() -> longIdleManager.authenticate(created.sessionToken()))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        assertThat(repository.findByTokenHash(TokenDigests.sha256(created.sessionToken()))).isEmpty();
    }

    @Test
    void revokesEverySessionForDeviceButKeepsOtherDevices() {
        SessionCreated chrome = manager.create(ACCOUNT, "Chrome", "chrome-agent", START);
        SessionCreated safari = manager.create(ACCOUNT, "Safari", "safari-agent", START.plusSeconds(1));

        manager.revoke(USER_ID, chrome.session().id());

        assertThat(repository.findByTokenHash(TokenDigests.sha256(chrome.sessionToken()))).isEmpty();
        assertThat(repository.findByTokenHash(TokenDigests.sha256(safari.sessionToken())))
                .contains(safari.session());
    }

    @Test
    void rejectsRevokingUnknownDevice() {
        manager.create(ACCOUNT, "Chrome", "chrome-agent", START);

        assertThatThrownBy(() -> manager.revoke(USER_ID, UUID.randomUUID()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.code()).isEqualTo(ErrorCode.NOT_FOUND);
                    assertThat(ex.status().value()).isEqualTo(404);
                });
    }

    @Test
    void logoutDeletesCurrentToken() {
        SessionCreated created = manager.create(ACCOUNT, "Chrome", "chrome-agent", START);

        manager.logout(created.sessionToken());

        assertThat(repository.findByTokenHash(TokenDigests.sha256(created.sessionToken()))).isEmpty();
    }

    private static AuthProperties properties() {
        return properties(Duration.ofDays(7), Duration.ofDays(30));
    }

    private static AuthProperties properties(Duration idleTimeout, Duration absoluteTimeout) {
        return new AuthProperties(16, 32, 1, 19456, 2, false, "zx_session", "csrf_token", "X-CSRF-Token",
                idleTimeout, absoluteTimeout, 5, Duration.ofMinutes(15), "author", "作者", "");
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void set(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    private static final class FakeSessionRepository implements SessionRepository {

        private final Map<UUID, Session> sessions = new HashMap<>();
        private final Map<String, UUID> byTokenHash = new HashMap<>();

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
            sessions.remove(sessionId);
            byTokenHash.entrySet().removeIf(entry -> entry.getValue().equals(sessionId));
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
            return Base64.getEncoder().encodeToString(bytes);
        }
    }
}
