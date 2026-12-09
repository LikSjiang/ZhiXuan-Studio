package com.zhixuan.studio.core.auth;

import com.zhixuan.studio.api.auth.model.AuthorAccount;
import com.zhixuan.studio.api.auth.repository.AuthorRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcAuthorRepository implements AuthorRepository {

    private final JdbcClient jdbcClient;

    public JdbcAuthorRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<AuthorAccount> findByUsername(String username) {
        return jdbcClient.sql("select id, display_name, password_hash from author_account where username = :username")
                .param("username", username)
                .query((rs, rowNum) -> new AuthorAccount(
                        rs.getObject("id", UUID.class),
                        rs.getString("display_name"),
                        rs.getString("password_hash")))
                .optional();
    }

    @Override
    public Optional<String> findDisplayNameById(UUID id) {
        return jdbcClient.sql("select display_name from author_account where id = :id")
                .param("id", id)
                .query(String.class)
                .optional();
    }

    @Override
    public boolean existsByUsername(String username) {
        Long count = jdbcClient.sql("select count(*) from author_account where username = :username")
                .param("username", username)
                .query(Long.class)
                .single();
        return count != null && count > 0;
    }

    @Override
    public void insert(String username, String displayName, String passwordHash) {
        jdbcClient.sql("""
                insert into author_account (username, display_name, password_hash)
                values (:username, :displayName, :passwordHash)
                """)
                .param("username", username)
                .param("displayName", displayName)
                .param("passwordHash", passwordHash)
                .update();
    }

    @Override
    public void updatePassword(String username, String passwordHash) {
        jdbcClient.sql("""
                update author_account
                   set password_hash = :hash, password_updated_at = now()
                 where username = :username
                """)
                .param("hash", passwordHash)
                .param("username", username)
                .update();
    }
}
