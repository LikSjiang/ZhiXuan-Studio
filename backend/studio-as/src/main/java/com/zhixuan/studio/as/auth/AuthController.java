package com.zhixuan.studio.as.auth;

import com.zhixuan.studio.api.auth.dto.AuthRequests.LoginRequest;
import com.zhixuan.studio.api.auth.dto.AuthResponses.DeviceList;
import com.zhixuan.studio.api.auth.dto.AuthResponses.DeviceResponse;
import com.zhixuan.studio.api.auth.dto.AuthResponses.SessionResponse;
import com.zhixuan.studio.api.auth.model.AuthenticatedUser;
import com.zhixuan.studio.api.auth.model.SessionIssued;
import com.zhixuan.studio.api.auth.service.AuthService;
import com.zhixuan.studio.core.auth.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/auth", "/api/v2/auth"})
public class AuthController {

    private final AuthService authService;
    private final AuthProperties properties;

    public AuthController(AuthService authService, AuthProperties properties) {
        this.authService = authService;
        this.properties = properties;
    }

    @PostMapping("/login")
    public ResponseEntity<SessionResponse> login(@Valid @RequestBody LoginRequest body,
                                                 @RequestHeader(value = "User-Agent", required = false) String userAgent,
                                                 HttpServletRequest request,
                                                 HttpServletResponse response) {
        SessionIssued issued = authService.login(
                body.username(), body.password(), body.deviceName(), userAgent, request.getRemoteAddr());
        writeAuthCookies(response, issued);
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(SessionResponse.from(issued));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        authService.logout(AuthFilter.readCookie(request, properties.sessionCookieName()));
        clearCookie(response, properties.sessionCookieName(), true);
        clearCookie(response, properties.csrfCookieName(), false);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/session")
    public ResponseEntity<SessionResponse> session(HttpServletRequest request) {
        String csrfCookie = AuthFilter.readCookie(request, properties.csrfCookieName());
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(SessionResponse.from(AuthFilter.currentUser(request), csrfCookie));
    }

    @GetMapping("/devices")
    public DeviceList devices(HttpServletRequest request) {
        AuthenticatedUser user = AuthFilter.currentUser(request);
        List<DeviceResponse> items = authService.listSessions(user).stream()
                .map(session -> DeviceResponse.from(session, user.session().id()))
                .toList();
        return new DeviceList(items);
    }

    @DeleteMapping("/devices/{deviceId}")
    public ResponseEntity<Void> revoke(@PathVariable UUID deviceId, HttpServletRequest request) {
        authService.revokeDevice(AuthFilter.currentUser(request), deviceId);
        return ResponseEntity.noContent().build();
    }

    private void writeAuthCookies(HttpServletResponse response, SessionIssued issued) {
        CookieWriter sessionCookie = new CookieWriter(properties.sessionCookieName(), issued.sessionToken(),
                properties.secureCookies(), true, "/", properties.absoluteTimeout());
        CookieWriter csrfCookie = new CookieWriter(properties.csrfCookieName(), issued.csrfToken(),
                properties.secureCookies(), false, "/", properties.absoluteTimeout());
        response.addHeader(HttpHeaders.SET_COOKIE, sessionCookie.header());
        response.addHeader(HttpHeaders.SET_COOKIE, csrfCookie.header());
    }

    private void clearCookie(HttpServletResponse response, String name, boolean httpOnly) {
        CookieWriter cookie = new CookieWriter(name, "", properties.secureCookies(), httpOnly, "/", java.time.Duration.ZERO);
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.header());
    }

    private record CookieWriter(String name, String value, boolean secure, boolean httpOnly, String path,
                                java.time.Duration maxAge) {
        String header() {
            StringBuilder builder = new StringBuilder()
                    .append(name).append('=').append(value)
                    .append("; Path=").append(path)
                    .append("; SameSite=Strict")
                    .append("; Max-Age=").append(maxAge.isZero() ? 0 : maxAge.toSeconds());
            if (secure) {
                builder.append("; Secure");
            }
            if (httpOnly) {
                builder.append("; HttpOnly");
            }
            return builder.toString();
        }
    }
}
