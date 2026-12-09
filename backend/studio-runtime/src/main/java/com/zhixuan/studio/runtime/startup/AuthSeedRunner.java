package com.zhixuan.studio.runtime.startup;

import com.zhixuan.studio.core.auth.AuthProperties;
import com.zhixuan.studio.core.auth.PasswordHasher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class AuthSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AuthSeedRunner.class);

    private final AuthProperties properties;
    private final PasswordHasher passwordHasher;
    private final JdbcClient jdbcClient;

    public AuthSeedRunner(AuthProperties properties, PasswordHasher passwordHasher, JdbcClient jdbcClient) {
        this.properties = properties;
        this.passwordHasher = passwordHasher;
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void run(ApplicationArguments args) {
        String username = properties.seedUsername();
        Long existing = jdbcClient.sql("select count(*) from author_account where username = :username")
                .param("username", username)
                .query(Long.class)
                .single();
        if (existing != null && existing > 0) {
            return;
        }
        if (!properties.hasSeedCredentials()) {
            log.warn("No author account exists and ZX_AUTHOR_PASSWORD is not set; login will fail until the CLI recovery command is used.");
            return;
        }
        String hash = passwordHasher.hash(properties.seedPassword());
        jdbcClient.sql("""
                insert into author_account (username, display_name, password_hash)
                values (:username, :displayName, :passwordHash)
                """)
                .param("username", username)
                .param("displayName", properties.seedDisplayName())
                .param("passwordHash", hash)
                .update();
        log.info("Seeded single author account '{}'. Change the password from the settings page after first login.", username);
    }
}
