package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.api.auth.model.AuthenticatedUser;
import com.zhixuan.studio.api.auth.model.AuthorAccount;
import com.zhixuan.studio.api.auth.model.Session;
import com.zhixuan.studio.api.auth.model.SessionIssued;
import com.zhixuan.studio.api.auth.repository.AuthorRepository;
import com.zhixuan.studio.api.auth.service.AuthService;
import com.zhixuan.studio.api.workspace.model.WorkspaceSummary;
import com.zhixuan.studio.api.workspace.service.WorkspaceService;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthServiceImpl implements AuthService {

    private final AuthProperties properties;
    private final PasswordHasher passwordHasher;
    private final Clock clock;
    private final AuthorRepository authors;
    private final SessionManager sessions;
    private final LoginRateLimiter rateLimiter;
    private final WorkspaceService workspaces;

    public AuthServiceImpl(AuthProperties properties, PasswordHasher passwordHasher, Clock clock,
                           AuthorRepository authors, SessionManager sessions,
                           LoginRateLimiter rateLimiter, WorkspaceService workspaces) {
        this.properties = properties;
        this.passwordHasher = passwordHasher;
        this.clock = clock;
        this.authors = authors;
        this.sessions = sessions;
        this.rateLimiter = rateLimiter;
        this.workspaces = workspaces;
    }

    @Override
    public SessionIssued login(String requestedUsername, String password, String deviceName, String userAgent, String remoteKey) {
        Instant now = clock.instant();
        rateLimiter.check(remoteKey, now);

        boolean usernameMatches = normalize(requestedUsername).equals(normalize(properties.seedUsername()));
        AuthorAccount account = usernameMatches ? requireAuthor() : null;
        String hash = account == null ? PasswordHasher.DUMMY_HASH : account.passwordHash();
        boolean passwordMatches = passwordHasher.matches(password, hash);
        if (account == null || !passwordMatches) {
            rateLimiter.recordFailure(remoteKey, now);
            throw new ApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED, "Invalid username or password");
        }
        rateLimiter.clear(remoteKey);
        WorkspaceSummary workspace = workspaces.ensureWorkspace(account.id());
        Session session = sessions.create(account, deviceName, userAgent, now);
        return new SessionIssued(session, account.id(), account.displayName(), workspace.id());
    }

    @Override
    public AuthenticatedUser authenticate(String sessionId) {
        Session session = sessions.authenticate(sessionId);
        String displayName = authors.findDisplayNameById(session.userId()).orElse("Author");
        WorkspaceSummary workspace = workspaces.ensureWorkspace(session.userId());
        return new AuthenticatedUser(session.userId(), displayName, workspace.id(), session);
    }

    @Override
    public void verifyCsrf(AuthenticatedUser user, String headerToken, String cookieToken) {
        if (headerToken == null || cookieToken == null
                || !constantTimeEquals(headerToken, user.session().csrfToken())
                || !constantTimeEquals(cookieToken, user.session().csrfToken())) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.CSRF_TOKEN_MISMATCH, "CSRF token missing or mismatched");
        }
    }

    @Override
    public List<Session> listSessions(AuthenticatedUser user) {
        return sessions.list(user.userId());
    }

    @Override
    public void revokeDevice(AuthenticatedUser user, UUID deviceId) {
        sessions.revoke(user.userId(), deviceId);
    }

    @Override
    public void logout(String sessionId) {
        sessions.logout(sessionId);
    }

    private AuthorAccount requireAuthor() {
        return authors.findByUsername(properties.seedUsername())
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
                        "Author account is not configured"));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean constantTimeEquals(String left, String right) {
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }
}
