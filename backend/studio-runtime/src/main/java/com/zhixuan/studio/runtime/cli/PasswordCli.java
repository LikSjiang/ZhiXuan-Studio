package com.zhixuan.studio.runtime.cli;

import com.zhixuan.studio.core.auth.PasswordHasher;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.io.Console;
import java.util.Arrays;

// Offline recovery path. Requires the app to be stopped so there is no concurrent password write.
// Usage: java -jar studio.jar --reset-password=<username>
public final class PasswordCli {

    private PasswordCli() {
    }

    public static void run(String username, JdbcClient jdbcClient, PasswordHasher hasher) {
        Long exists = jdbcClient.sql("select count(*) from author_account where username = :username")
                .param("username", username)
                .query(Long.class)
                .single();
        if (exists == null || exists == 0) {
            throw new IllegalArgumentException("Unknown account: " + username);
        }
        Console console = System.console();
        if (console == null) {
            throw new IllegalStateException("Interactive terminal required; do not pipe passwords.");
        }
        char[] first = console.readPassword("New password (>= 8 chars): ");
        char[] second = console.readPassword("Repeat new password: ");
        try {
            if (first == null || first.length < 8) {
                throw new IllegalArgumentException("Password too short");
            }
            if (!Arrays.equals(first, second)) {
                throw new IllegalArgumentException("Passwords do not match");
            }
            String hash = hasher.hash(new String(first));
            jdbcClient.sql("""
                    update author_account
                       set password_hash = :hash, password_updated_at = now()
                     where username = :username
                    """)
                    .param("hash", hash)
                    .param("username", username)
                    .update();
            System.out.println("Password updated for " + username + ". Restart the service to continue.");
        } finally {
            if (first != null) Arrays.fill(first, '\0');
            if (second != null) Arrays.fill(second, '\0');
        }
    }
}
