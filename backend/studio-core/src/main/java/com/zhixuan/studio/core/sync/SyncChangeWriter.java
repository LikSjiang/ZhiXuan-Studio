package com.zhixuan.studio.core.sync;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Types;
import java.util.UUID;

@Component
public class SyncChangeWriter {

    private final JdbcClient jdbcClient;
    private final JsonMapper jsonMapper;

    public SyncChangeWriter(JdbcClient jdbcClient, JsonMapper jsonMapper) {
        this.jdbcClient = jdbcClient;
        this.jsonMapper = jsonMapper;
    }

    public void append(UUID workspaceId, UUID bookId, String objectType, UUID objectId, String changeType,
                       long version, Object payload) {
        String json = payload == null ? null : jsonMapper.writeValueAsString(payload);
        jdbcClient.sql("""
                        insert into sync_change
                            (workspace_id, book_id, object_type, object_id, change_type, version, payload)
                        values (:workspaceId, :bookId, :objectType, :objectId, :changeType, :version, :payload::jsonb)
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("objectType", objectType)
                .param("objectId", objectId)
                .param("changeType", changeType)
                .param("version", version)
                .param("payload", json, Types.VARCHAR)
                .update();
    }
}
