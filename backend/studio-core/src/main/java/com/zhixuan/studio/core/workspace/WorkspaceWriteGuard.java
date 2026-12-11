package com.zhixuan.studio.core.workspace;

import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class WorkspaceWriteGuard {

    private final JdbcClient jdbcClient;

    public WorkspaceWriteGuard(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void requireWritable(UUID workspaceId) {
        boolean switching = jdbcClient.sql("select switching from workspace where id = :id")
                .param("id", workspaceId)
                .query(Boolean.class)
                .optional()
                .orElseThrow(ApiException::unauthenticated);
        if (switching) {
            throw new ApiException(HttpStatus.LOCKED, ErrorCode.WORKSPACE_SWITCHING,
                    "Workspace is switching to a restored copy", true);
        }
    }
}
