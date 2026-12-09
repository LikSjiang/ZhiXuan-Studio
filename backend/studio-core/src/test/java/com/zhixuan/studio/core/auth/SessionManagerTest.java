package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.api.auth.model.AuthorAccount;
import com.zhixuan.studio.api.auth.model.Session;
import com.zhixuan.studio.api.auth.repository.SessionRepository;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SessionManagerTest {

    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID USER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final AuthorAccount ACCOUNT = new AuthorAccount(USER_ID, "作者", "password-hash");

    private final AuthProperties properties = properties();
    private final MutableClock clock = new MutableClock(START);
    private final FakeSessionRepository repository = new FakeSessionRepository();
    private final SessionManager manager = new SessionManager(repository, properties, clock);

    @Test
    void createsSessionWithIdleAndAbsoluteExpiry() {
        Session session = manager.create(ACCOUNT, "Chrome", "test-agent", START);

        assertThat(session.userId()).isEqualTo(USER_ID);
        assertThat(session.deviceName()).isEqualTo("Chrome");
        assertThat(session.userAgent()).isEqualTo("test-agent");
        assertThat(session.createdAt()).isEqualTo(START);
        assertThat(session.lastSeenAt()).isEqualTo(START);
        assertThat(session.idleExpiresAt()).isEqualTo(START.plus(Duration.ofDays(7)));
        assertThat(session.absoluteExpiresAt()).isEqualTo(START.plus(Duration.ofDays(30)));
        assertThat(session.id()).isNotBlank();
        assertThat(session.csrfToken()).isNotBlank();
        assertThat(repository.find(session.id())).contains(session);
    }

    @Test
    void authenticatesAndSlidesIdleExpiryWithoutMovingAbsoluteExpiry() {
        Session created = manager.create(ACCOUNT, "Chrome", "test-agent", START);
        Instant later = START.plus(Duration.ofHours(1));
        clock.set(later);

        Session refreshed = manager.authenticate(created.id());

        assertThat(refreshed.lastSeenAt()).isEqualTo(later);
        assertThat(refreshed.idleExpiresAt()).isEqualTo(later.plus(Duration.ofDays(7)));
        assertThat(refreshed.absoluteExpiresAt()).isEqualTo(created.absoluteExpiresAt());
        assertThat(repository.find(created.id())).contains(refreshed);
    }

    @Test
    void capsSlidingExpiryAtAbsoluteExpiry() {
        SessionManager longIdleManager = new SessionManager(repository,
                properties(Duration.ofDays(60), Duration.ofDays(30)), clock);
        Session created = longIdleManager.create(ACCOUNT, "Chrome", "test-agent", START);
        clock.set(created.absoluteExpiresAt().minus(Duration.ofHours(1)));

        Session refreshed = longIdleManager.authenticate(created.id());

        assertThat(refreshed.idleExpiresAt()).isEqualTo(created.absoluteExpiresAt());
    }

    @Test
    void deletesExpiredSession() {
        Session created = manager.create(ACCOUNT, "Chrome", "test-agent", START);
        clock.set(created.idleExpiresAt());

        assertThatThrownBy(() -> manager.authenticate(created.id()))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        assertThat(repository.find(created.id())).isEmpty();
    }

    @Test
    void deletesSessionAtAbsoluteExpiryEvenWithLongIdleTimeout() {
        SessionManager longIdleManager = new SessionManager(repository,
                properties(Duration.ofDays(60), Duration.ofDays(30)), clock);
        Session created = longIdleManager.create(ACCOUNT, "Chrome", "test-agent", START);
        clock.set(created.absoluteExpiresAt());

        assertThatThrownBy(() -> longIdleManager.authenticate(created.id()))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.code()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        assertThat(repository.find(created.id())).isEmpty();
    }

    @Test
    void revokesEverySessionForDeviceButKeepsOtherDevices() {
        Session chrome = manager.create(ACCOUNT, "Chrome", "chrome-agent", START);
        Session safari = manager.create(ACCOUNT, "Safari", "safari-agent", START.plusSeconds(1));

        manager.revoke(USER_ID, chrome.deviceId());

        assertThat(repository.find(chrome.id())).isEmpty();
        assertThat(repository.find(safari.id())).contains(safari);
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

        private final Map<String, Session> sessions = new HashMap<>();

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
            sessions.values().removeIf(session ->
                    session.userId().equals(userId) && session.deviceId().equals(deviceId));
        }
    }
}
