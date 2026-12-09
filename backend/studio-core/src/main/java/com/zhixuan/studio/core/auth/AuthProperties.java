package com.zhixuan.studio.core.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "studio.auth")
public record AuthProperties(
        int argon2SaltLength,
        int argon2HashLength,
        int argon2Parallelism,
        int argon2MemoryKib,
        int argon2Iterations,
        boolean secureCookies,
        String sessionCookieName,
        String csrfCookieName,
        String csrfHeaderName,
        Duration idleTimeout,
        Duration absoluteTimeout,
        int maxLoginFailures,
        Duration loginFailureWindow,
        String seedUsername,
        String seedDisplayName,
        String seedPassword
) {

    public boolean hasSeedCredentials() {
        return seedPassword != null && !seedPassword.isBlank();
    }
}
