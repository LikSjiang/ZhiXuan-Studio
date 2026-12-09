package com.zhixuan.studio.core.auth;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class PasswordHasher {

    public static final String DUMMY_HASH =
            "$argon2id$v=19$m=19456,t=2,p=1$c2FsdHNhbHRzYWx0c2FsdA$sZm5Gv1RcCqbfZ5YpZ3J7qfF5wG2lqVbtg6lZnS9mzM";

    private final PasswordEncoder encoder;

    public PasswordHasher(AuthProperties properties) {
        this.encoder = new Argon2PasswordEncoder(
                properties.argon2SaltLength(),
                properties.argon2HashLength(),
                properties.argon2Parallelism(),
                properties.argon2MemoryKib(),
                properties.argon2Iterations());
    }

    public String hash(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null) {
            return false;
        }
        try {
            return encoder.matches(rawPassword, storedHash);
        } catch (IllegalArgumentException malformedHash) {
            return false;
        }
    }
}
