package com.zhixuan.studio.auth;

import com.zhixuan.studio.api.error.ApiException;
import com.zhixuan.studio.api.error.ErrorCode;
import com.zhixuan.studio.book.BookService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuthProperties properties;
    private final PasswordHasher passwordHasher;
    private final Clock clock;
    private final SessionRepository sessions;
    private final JdbcClient jdbcClient;
    private final ConcurrentHashMap<String, FailureWindow> failures = new ConcurrentHashMap<>();
    private final BookService bookService;

    public AuthService(AuthProperties properties, PasswordHasher passwordHasher, Clock clock,
                       SessionRepository sessions, JdbcClient jdbcClient, BookService bookService) {
        this.properties = properties;
        this.passwordHasher = passwordHasher;
        this.clock = clock;
        this.sessions = sessions;
        this.jdbcClient = jdbcClient;
        this.bookService = bookService;
    }

    public UUID workspaceId(UUID ownerId) {
        return bookService.ensureWorkspace(ownerId).id();
    }

    private AuthorAccount author() {
        return jdbcClient.sql("select id, display_name, password_hash from author_account where username = :username")
                .param("username", properties.seedUsername())
                .query((rs, rowNum) -> new AuthorAccount(
                        rs.getObject("id", UUID.class),
                        rs.getString("display_name"),
                        rs.getString("password_hash")))
                .optional()
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
                        "Author account is not configured"));
    }

    public SessionIssued login(String requestedUsername, String password, String deviceName, String userAgent, String remoteKey) {
        Instant now = clock.instant();
        enforceRateLimit(remoteKey, now);

        boolean usernameMatches = normalize(requestedUsername).equals(normalize(properties.seedUsername()));
        AuthorAccount account = usernameMatches ? author() : null;
        String hash = account == null ? PasswordHasher.DUMMY_HASH : account.passwordHash();
        boolean passwordMatches = passwordHasher.matches(password, hash);
        if (account == null || !passwordMatches) {
            recordFailure(remoteKey, now);
            throw new ApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED, "Invalid username or password");
        }
        failures.remove(remoteKey);
        return new SessionIssued(createSession(account, deviceName, userAgent, now), account.id(), account.displayName());
    }

    public AuthenticatedUser authenticate(String sessionId) {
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
        String displayName = jdbcClient.sql("select display_name from author_account where id = :id")
                .param("id", refreshed.userId())
                .query(String.class)
                .optional()
                .orElse("Author");
        return new AuthenticatedUser(refreshed.userId(), displayName, workspaceId(refreshed.userId()), refreshed);
    }

    public void verifyCsrf(AuthenticatedUser user, String headerToken, String cookieToken) {
        if (headerToken == null || cookieToken == null
                || !constantTimeEquals(headerToken, user.session().csrfToken())
                || !constantTimeEquals(cookieToken, user.session().csrfToken())) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.CSRF_TOKEN_MISMATCH, "CSRF token missing or mismatched");
        }
    }

    public List<Session> listSessions(AuthenticatedUser user) {
        Instant now = clock.instant();
        return sessions.findByUser(user.userId()).stream()
                .filter(session -> !session.isExpired(now))
                .sorted(Comparator.comparing(Session::lastSeenAt).reversed())
                .toList();
    }

    public void revokeDevice(AuthenticatedUser user, UUID deviceId) {
        boolean owned = listSessions(user).stream().anyMatch(session -> session.deviceId().equals(deviceId));
        if (!owned) {
            throw ApiException.notFound();
        }
        sessions.deleteByDevice(user.userId(), deviceId);
    }

    public void logout(String sessionId) {
        if (sessionId != null) {
            sessions.delete(sessionId);
        }
    }

    private Session createSession(AuthorAccount account, String deviceName, String userAgent, Instant now) {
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

    private void enforceRateLimit(String remoteKey, Instant now) {
        FailureWindow window = failures.get(remoteKey);
        if (window == null) {
            return;
        }
        if (now.isAfter(window.startedAt().plus(properties.loginFailureWindow()))) {
            failures.remove(remoteKey, window);
            return;
        }
        if (window.count().get() >= properties.maxLoginFailures()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.RATE_LIMITED, "Too many login attempts", true);
        }
    }

    private void recordFailure(String remoteKey, Instant now) {
        failures.compute(remoteKey, (key, existing) -> {
            if (existing == null || now.isAfter(existing.startedAt().plus(properties.loginFailureWindow()))) {
                return new FailureWindow(now);
            }
            existing.count().incrementAndGet();
            return existing;
        });
    }

    private static String safeDeviceName(String deviceName) {
        String trimmed = deviceName == null ? "" : deviceName.trim();
        if (trimmed.isEmpty()) {
            return "Unnamed device";
        }
        return trimmed.length() > 128 ? trimmed.substring(0, 128) : trimmed;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static boolean constantTimeEquals(String left, String right) {
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    public record SessionIssued(Session session, UUID userId, String displayName) {
    }

    public record AuthorAccount(UUID id, String displayName, String passwordHash) {
    }

    private record FailureWindow(Instant startedAt, AtomicInteger count) {
        FailureWindow(Instant startedAt) {
            this(startedAt, new AtomicInteger(1));
        }
    }
}
