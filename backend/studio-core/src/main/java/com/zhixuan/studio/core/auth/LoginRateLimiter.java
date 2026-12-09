package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class LoginRateLimiter {

    private final AuthProperties properties;
    private final ConcurrentHashMap<String, FailureWindow> failures = new ConcurrentHashMap<>();

    public LoginRateLimiter(AuthProperties properties) {
        this.properties = properties;
    }

    public void check(String remoteKey, Instant now) {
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

    public void recordFailure(String remoteKey, Instant now) {
        failures.compute(remoteKey, (key, existing) -> {
            if (existing == null || now.isAfter(existing.startedAt().plus(properties.loginFailureWindow()))) {
                return new FailureWindow(now);
            }
            existing.count().incrementAndGet();
            return existing;
        });
    }

    public void clear(String remoteKey) {
        failures.remove(remoteKey);
    }

    private record FailureWindow(Instant startedAt, AtomicInteger count) {
        FailureWindow(Instant startedAt) {
            this(startedAt, new AtomicInteger(1));
        }
    }
}
