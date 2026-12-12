package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.CreateProjectRequest;
import com.zhixuan.studio.api.workbench.model.WorkbenchDocumentState;
import com.zhixuan.studio.api.workbench.model.WorkbenchProjectSummary;
import com.zhixuan.studio.api.workbench.repository.WorkbenchRepository;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcWorkbenchRepository implements WorkbenchRepository {

    private static final String PROJECT_COLUMNS = """
            id, workspace_id, title, author_name, status, revision, schema_version,
            created_at, updated_at
            """;

    private final JdbcClient jdbcClient;
    private final JsonMapper objectMapper;

    public JdbcWorkbenchRepository(JdbcClient jdbcClient, JsonMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public List<WorkbenchProjectSummary> listByWorkspace(UUID workspaceId, boolean includeArchived) {
        return jdbcClient.sql("select " + PROJECT_COLUMNS + """
                 from workbench_project
                 where workspace_id = :workspaceId
                   and (:includeArchived or status = 'active')
                 order by updated_at desc
                """)
                .param("workspaceId", workspaceId)
                .param("includeArchived", includeArchived)
                .query(this::mapProject)
                .list();
    }

    @Override
    public Optional<WorkbenchProjectSummary> findByIdAndWorkspace(UUID workspaceId, UUID projectId) {
        return jdbcClient.sql("select " + PROJECT_COLUMNS + """
                 from workbench_project
                 where id = :projectId and workspace_id = :workspaceId
                """)
                .param("projectId", projectId)
                .param("workspaceId", workspaceId)
                .query(this::mapProject)
                .optional();
    }

    @Override
    public Optional<WorkbenchDocumentState> findDocument(UUID workspaceId, UUID projectId) {
        return jdbcClient.sql("""
                select p.id, p.revision, p.schema_version, d.updated_at, d.payload::text as payload
                  from workbench_project p
                  join workbench_document d on d.project_id = p.id
                 where p.id = :projectId and p.workspace_id = :workspaceId
                """)
                .param("projectId", projectId)
                .param("workspaceId", workspaceId)
                .query((rs, rowNum) -> new WorkbenchDocumentState(
                        parse(rs.getString("payload")),
                        rs.getLong("revision"),
                        rs.getInt("schema_version"),
                        instant(rs, "updated_at")))
                .optional();
    }

    @Override
    public WorkbenchProjectSummary create(UUID workspaceId, CreateProjectRequest request,
                                          JsonNode document, int payloadBytes) {
        UUID projectId = UUID.randomUUID();
        WorkbenchProjectSummary project = jdbcClient.sql("""
                insert into workbench_project (id, workspace_id, title, author_name, status)
                values (:id, :workspaceId, :title, :authorName, 'active')
                returning
                """ + PROJECT_COLUMNS)
                .param("id", projectId)
                .param("workspaceId", workspaceId)
                .param("title", request.title().trim())
                .param("authorName", request.authorName() == null ? "" : request.authorName().trim())
                .query(this::mapProject)
                .single();
        jdbcClient.sql("""
                insert into workbench_document (project_id, payload, payload_bytes)
                values (:projectId, cast(:payload as jsonb), :payloadBytes)
                """)
                .param("projectId", projectId)
                .param("payload", write(document))
                .param("payloadBytes", payloadBytes)
                .update();
        return project;
    }

    @Override
    public WorkbenchProjectSummary updateMetadata(UUID workspaceId, UUID projectId, long baseRevision,
                                                   String title, String authorName, String status) {
        Optional<WorkbenchProjectSummary> updated = jdbcClient.sql("""
                update workbench_project
                   set title = :title,
                       author_name = :authorName,
                       status = :status,
                       revision = revision + 1,
                       updated_at = now()
                 where id = :projectId
                   and workspace_id = :workspaceId
                   and revision = :baseRevision
                returning
                """ + PROJECT_COLUMNS)
                .param("title", title)
                .param("authorName", authorName)
                .param("status", status)
                .param("projectId", projectId)
                .param("workspaceId", workspaceId)
                .param("baseRevision", baseRevision)
                .query(this::mapProject)
                .optional();
        if (updated.isPresent()) {
            return updated.get();
        }
        WorkbenchProjectSummary current = findByIdAndWorkspace(workspaceId, projectId)
                .orElseThrow(ApiException::notFound);
        throw versionConflict(current.revision());
    }

    @Override
    public void archive(UUID workspaceId, UUID projectId) {
        WorkbenchProjectSummary current = findByIdAndWorkspace(workspaceId, projectId)
                .orElseThrow(ApiException::notFound);
        if ("archived".equals(current.status())) {
            return;
        }
        jdbcClient.sql("""
                update workbench_project
                   set status = 'archived',
                       revision = revision + 1,
                       updated_at = now()
                 where id = :projectId and workspace_id = :workspaceId
                """)
                .param("projectId", projectId)
                .param("workspaceId", workspaceId)
                .update();
    }

    @Override
    public WorkbenchProjectSummary saveDocument(UUID workspaceId, UUID projectId, long baseRevision,
                                                 JsonNode document, int payloadBytes) {
        WorkbenchProjectSummary current = jdbcClient.sql("select " + PROJECT_COLUMNS + """
                 from workbench_project
                 where id = :projectId and workspace_id = :workspaceId
                 for update
                """)
                .param("projectId", projectId)
                .param("workspaceId", workspaceId)
                .query(this::mapProject)
                .optional()
                .orElseThrow(ApiException::notFound);
        if ("archived".equals(current.status())) {
            throw projectArchived(current.revision());
        }
        if (current.revision() != baseRevision) {
            throw versionConflict(current.revision());
        }
        int documentUpdated = jdbcClient.sql("""
                update workbench_document
                   set payload = cast(:payload as jsonb),
                       payload_bytes = :payloadBytes,
                       updated_at = now()
                 where project_id = :projectId
                """)
                .param("payload", write(document))
                .param("payloadBytes", payloadBytes)
                .param("projectId", projectId)
                .update();
        if (documentUpdated == 0) {
            jdbcClient.sql("""
                    insert into workbench_document (project_id, payload, payload_bytes)
                    values (:projectId, cast(:payload as jsonb), :payloadBytes)
                    """)
                    .param("projectId", projectId)
                    .param("payload", write(document))
                    .param("payloadBytes", payloadBytes)
                    .update();
        }
        jdbcClient.sql("""
                update workbench_project
                   set revision = revision + 1,
                       updated_at = now()
                 where id = :projectId and workspace_id = :workspaceId
                """)
                .param("projectId", projectId)
                .param("workspaceId", workspaceId)
                .update();
        return findByIdAndWorkspace(workspaceId, projectId).orElseThrow(ApiException::notFound);
    }

    private WorkbenchProjectSummary mapProject(ResultSet rs, int rowNum) throws SQLException {
        return new WorkbenchProjectSummary(
                rs.getObject("id", UUID.class),
                rs.getObject("workspace_id", UUID.class),
                rs.getString("title"),
                rs.getString("author_name"),
                rs.getString("status"),
                rs.getLong("revision"),
                rs.getInt("schema_version"),
                instant(rs, "created_at"),
                instant(rs, "updated_at")
        );
    }

    private Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getTimestamp(column).toInstant();
    }

    private String write(JsonNode document) {
        try {
            return objectMapper.writeValueAsString(document);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize workbench document", ex);
        }
    }

    private JsonNode parse(String payload) {
        try {
            return objectMapper.readTree(payload);
        } catch (Exception ex) {
            throw new IllegalStateException("Stored workbench document is invalid", ex);
        }
    }

    private ApiException versionConflict(long currentRevision) {
        return new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                "Document revision conflict", Map.of("currentRevision", currentRevision));
    }

    private ApiException projectArchived(long currentRevision) {
        return new ApiException(HttpStatus.CONFLICT, ErrorCode.PROJECT_ARCHIVED,
                "Archived project cannot be modified", Map.of("currentRevision", currentRevision));
    }
}
