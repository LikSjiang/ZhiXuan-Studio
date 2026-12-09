package com.zhixuan.studio.runtime.cli;

import com.zhixuan.studio.core.auth.PasswordHasher;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class PasswordCliRunner implements ApplicationRunner {

    private final JdbcClient jdbcClient;
    private final PasswordHasher hasher;
    private final ConfigurableApplicationContext context;

    public PasswordCliRunner(JdbcClient jdbcClient, PasswordHasher hasher, ConfigurableApplicationContext context) {
        this.jdbcClient = jdbcClient;
        this.hasher = hasher;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!args.containsOption("reset-password")) {
            return;
        }
        String username = args.getOptionValues("reset-password").getFirst();
        PasswordCli.run(username, jdbcClient, hasher);
        int exitCode = SpringApplication.exit(context, () -> 0);
        System.exit(exitCode);
    }
}
