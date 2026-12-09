package com.zhixuan.studio.core.workspace;

import com.zhixuan.studio.api.workspace.model.WorkspaceSummary;
import com.zhixuan.studio.api.workspace.repository.WorkspaceRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcWorkspaceRepository implements WorkspaceRepository {

    private final JdbcClient jdbcClient;

    public JdbcWorkspaceRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<WorkspaceSummary> findActiveByOwner(UUID ownerId) {
        return jdbcClient.sql("select id, owner_id, name from workspace where owner_id = :ownerId and is_active")
                .param("ownerId", ownerId)
                .query((rs, rowNum) -> new WorkspaceSummary(
                        rs.getObject("id", UUID.class),
                        rs.getObject("owner_id", UUID.class),
                        rs.getString("name")))
                .optional();
    }

    @Override
    public WorkspaceSummary create(UUID ownerId, String name) {
        UUID id = UUID.randomUUID();
        jdbcClient.sql("""
                insert into workspace (id, owner_id, name, is_active)
                values (:id, :ownerId, :name, true)
                """)
                .param("id", id)
                .param("ownerId", ownerId)
                .param("name", name)
                .update();
        return new WorkspaceSummary(id, ownerId, name);
    }
}
