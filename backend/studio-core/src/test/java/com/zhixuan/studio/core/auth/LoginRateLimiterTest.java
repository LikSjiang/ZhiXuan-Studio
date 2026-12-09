package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginRateLimiterTest {

    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    private final AuthProperties properties = properties(5, Duration.ofMinutes(15));
    private final LoginRateLimiter limiter = new LoginRateLimiter(properties);

    @Test
    void blocksAfterConfiguredFailuresWithinWindow() {
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure("127.0.0.1", START.plusSeconds(i));
        }

        assertThatThrownBy(() -> limiter.check("127.0.0.1", START.plusSeconds(5)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.code()).isEqualTo(ErrorCode.RATE_LIMITED);
                    assertThat(ex.status().value()).isEqualTo(429);
                    assertThat(ex.retryable()).isTrue();
                });
    }

    @Test
    void resetsWindowAfterFailureWindowElapses() {
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure("127.0.0.1", START);
        }

        Instant stale = START.plus(Duration.ofMinutes(15)).plusSeconds(1);
        assertThatCode(() -> limiter.check("127.0.0.1", stale)).doesNotThrowAnyException();
        limiter.recordFailure("127.0.0.1", stale);
        assertThatCode(() -> limiter.check("127.0.0.1", stale)).doesNotThrowAnyException();
    }

    @Test
    void successfulLoginClearsFailures() {
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure("127.0.0.1", START);
        }

        limiter.clear("127.0.0.1");

        assertThatCode(() -> limiter.check("127.0.0.1", START)).doesNotThrowAnyException();
    }

    private static AuthProperties properties(int maxFailures, Duration failureWindow) {
        return new AuthProperties(16, 32, 1, 19456, 2, false, "zx_session", "csrf_token", "X-CSRF-Token",
                Duration.ofDays(7), Duration.ofDays(30), maxFailures, failureWindow, "author", "作者", "");
    }
}
