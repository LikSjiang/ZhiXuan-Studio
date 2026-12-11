package com.zhixuan.studio.as.idempotency;

import com.zhixuan.studio.api.auth.model.CurrentUser;
import com.zhixuan.studio.as.auth.AuthFilter;
import com.zhixuan.studio.as.web.RequestIds;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.common.error.ErrorEnvelope;
import com.zhixuan.studio.core.idempotency.IdempotencyService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class IdempotencyFilter extends OncePerRequestFilter {

    private static final String HEADER = "Idempotency-Key";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final IdempotencyService idempotency;
    private final JsonMapper jsonMapper;

    public IdempotencyFilter(IdempotencyService idempotency, JsonMapper jsonMapper) {
        this.idempotency = idempotency;
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/v1/") || SAFE_METHODS.contains(request.getMethod())
                || path.startsWith("/api/v1/auth/")) {
            return true;
        }
        String key = request.getHeader(HEADER);
        if (key == null || key.isBlank()) {
            return true;
        }
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase().startsWith("multipart/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String rawKey = request.getHeader(HEADER);
        UUID key;
        try {
            key = UUID.fromString(rawKey);
        } catch (IllegalArgumentException ex) {
            writeError(response, request, new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                    "Idempotency-Key must be a UUID"));
            return;
        }
        CurrentUser user = currentUser(request);
        CachedBodyRequest requestWrapper = new CachedBodyRequest(request);
        byte[] requestBody = requestWrapper.body();
        String requestHash = requestHash(request, requestBody);
        IdempotencyService.StoredResponse stored;
        try {
            stored = idempotency.replayOrReserve(user.workspaceId(), key, requestHash).orElse(null);
        } catch (ApiException ex) {
            writeError(response, request, ex);
            return;
        }
        if (stored != null) {
            response.setStatus(stored.status());
            if (stored.body() != null && !stored.body().isBlank()) {
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.getOutputStream().write(stored.body().getBytes(StandardCharsets.UTF_8));
            }
            return;
        }
        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);
        chain.doFilter(requestWrapper, responseWrapper);
        byte[] body = responseWrapper.getContentAsByteArray();
        String responseJson = body.length == 0 ? null : new String(body, StandardCharsets.UTF_8);
        if (responseJson == null || isValidJson(responseJson)) {
            idempotency.complete(user.workspaceId(), key, responseWrapper.getStatus(), responseJson);
        }
        responseWrapper.copyBodyToResponse();
    }

    private CurrentUser currentUser(HttpServletRequest request) {
        Object value = request.getAttribute(AuthFilter.CURRENT_PRINCIPAL);
        if (value instanceof CurrentUser user) {
            return user;
        }
        throw ApiException.unauthenticated();
    }

    private String requestHash(HttpServletRequest request, byte[] body) {
        String value = request.getMethod() + "\n" + request.getRequestURI() + "\n"
                + (request.getQueryString() == null ? "" : request.getQueryString()) + "\n"
                + new String(body, StandardCharsets.UTF_8);
        return sha256(value);
    }

    private boolean isValidJson(String value) {
        try {
            jsonMapper.readTree(value);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private void writeError(HttpServletResponse response, HttpServletRequest request, ApiException ex)
            throws IOException {
        response.setStatus(ex.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        jsonMapper.writeValue(response.getOutputStream(),
                ErrorEnvelope.of(ex.code(), ex.getMessage(), RequestIds.of(request)));
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static final class CachedBodyRequest extends HttpServletRequestWrapper {

        private final byte[] body;

        private CachedBodyRequest(HttpServletRequest request) throws IOException {
            super(request);
            this.body = request.getInputStream().readAllBytes();
        }

        private byte[] body() {
            return body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream source = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public int read() {
                    return source.read();
                }

                @Override
                public int read(byte[] target, int offset, int length) {
                    return source.read(target, offset, length);
                }

                @Override
                public boolean isFinished() {
                    return source.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(jakarta.servlet.ReadListener readListener) {
                    throw new UnsupportedOperationException();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
