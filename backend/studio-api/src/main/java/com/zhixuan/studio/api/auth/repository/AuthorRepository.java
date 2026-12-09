package com.zhixuan.studio.api.auth.repository;

import com.zhixuan.studio.api.auth.model.AuthorAccount;

import java.util.Optional;
import java.util.UUID;

public interface AuthorRepository {

    Optional<AuthorAccount> findByUsername(String username);

    Optional<String> findDisplayNameById(UUID id);

    boolean existsByUsername(String username);

    void insert(String username, String displayName, String passwordHash);

    void updatePassword(String username, String passwordHash);
}
