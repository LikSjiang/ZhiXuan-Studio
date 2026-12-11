package com.zhixuan.studio.as.auth;

import com.zhixuan.studio.api.auth.model.AuthenticatedUser;
import com.zhixuan.studio.api.auth.model.CurrentUser;
import com.zhixuan.studio.api.auth.service.AuthService;
import com.zhixuan.studio.as.web.RequestIds;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.common.error.ErrorEnvelope;
import com.zhixuan.studio.core.auth.AuthProperties;
import com.zhixuan.studio.core.workspace.WorkspaceWriteGuard;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthFilter extends OncePerRequestFilter {

    public static final String CURRENT_USER = AuthFilter.class.getName() + ".currentUser";
    public static final String CURRENT_PRINCIPAL = AuthFilter.class.getName() + ".currentPrincipal";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final Set<String> PUBLIC_PATHS = Set.of("/api/v1/auth/login", "/api/v1/auth/logout");

    private final AuthService authService;
    private final AuthProperties properties;
    private final JsonMapper objectMapper;
    private final WorkspaceWriteGuard writeGuard;

    public AuthFilter(AuthService authService, AuthProperties properties, JsonMapper objectMapper,
                      WorkspaceWriteGuard writeGuard) {
        this.authService = authService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.writeGuard = writeGuard;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/")
                || path.startsWith("/api-docs")
                || path.equals("/api/v1/health");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        String method = request.getMethod();
        try {
            if (PUBLIC_PATHS.contains(path)) {
                chain.doFilter(request, response);
                return;
            }
            String sessionId = readCookie(request, properties.sessionCookieName());
            AuthenticatedUser user = authService.authenticate(sessionId);
            if (!SAFE_METHODS.contains(method)) {
                authService.verifyCsrf(user,
                        request.getHeader(properties.csrfHeaderName()),
                        readCookie(request, properties.csrfCookieName()));
                writeGuard.requireWritable(user.workspaceId());
            }
            request.setAttribute(CURRENT_USER, user);
            request.setAttribute(CURRENT_PRINCIPAL,
                    new CurrentUser(user.userId(), user.displayName(), user.workspaceId(), user.session().deviceId()));
            chain.doFilter(request, response);
        } catch (ApiException ex) {
            writeError(response, ex, request);
        }
    }

    private void writeError(HttpServletResponse response, ApiException ex, HttpServletRequest request) throws IOException {
        response.setStatus(ex.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ErrorEnvelope envelope = ErrorEnvelope.of(ex.code(), ex.getMessage(), RequestIds.of(request));
        objectMapper.writeValue(response.getOutputStream(), envelope);
    }

    public static String readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    public static AuthenticatedUser currentUser(HttpServletRequest request) {
        Object value = request.getAttribute(CURRENT_USER);
        if (value instanceof AuthenticatedUser user) {
            return user;
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED, "Session is missing or expired");
    }
}
