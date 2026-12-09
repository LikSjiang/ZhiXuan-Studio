package com.zhixuan.studio.api.auth.repository;

import com.zhixuan.studio.api.auth.model.Session;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SessionRepository {

    void save(Session session);

    Optional<Session> find(String sessionId);

    List<Session> findByUser(UUID userId);

    void delete(String sessionId);

    void deleteByDevice(UUID userId, UUID deviceId);
}
