package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.CreateProjectRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.RestoreSnapshotRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SaveWorkbenchDocumentResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SnapshotDetail;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SnapshotSummary;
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

    private static final String SNAPSHOT_COLUMNS = """
            id, project_id, project_revision, reason, label, payload_bytes, created_at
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
        maybeCreateAutoSnapshot(projectId, current.revision());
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

    @Override
    public List<SnapshotSummary> listSnapshots(UUID workspaceId, UUID projectId, int limit, String reason) {
        String filter = reason == null ? "" : " and s.reason = :reason";
        String sql = "select s.id as id, s.project_id as project_id, s.project_revision as project_revision,"
                + " s.reason as reason, s.label as label, s.payload_bytes as payload_bytes,"
                + " s.created_at as created_at"
                + " from workbench_snapshot s"
                + " join workbench_project p on p.id = s.project_id"
                + " where p.id = :projectId and p.workspace_id = :workspaceId"
                + filter
                + " order by s.created_at desc limit :limit";
        var statement = jdbcClient.sql(sql)
                .param("projectId", projectId)
                .param("workspaceId", workspaceId)
                .param("limit", limit);
        if (reason != null) statement = statement.param("reason", reason);
        return statement.query(this::mapSnapshot).list();
    }

    @Override
    public Optional<SnapshotDetail> findSnapshot(UUID workspaceId, UUID projectId, UUID snapshotId) {
        return jdbcClient.sql("""
                select s.id, s.project_id, s.project_revision, s.reason, s.label,
                       s.payload_bytes, s.created_at, s.payload::text as payload
                  from workbench_snapshot s
                  join workbench_project p on p.id = s.project_id
                 where s.id = :snapshotId
                   and s.project_id = :projectId
                   and p.workspace_id = :workspaceId
                """)
                .param("snapshotId", snapshotId)
                .param("projectId", projectId)
                .param("workspaceId", workspaceId)
                .query((rs, rowNum) -> new SnapshotDetail(
                        rs.getObject("id", UUID.class),
                        rs.getObject("project_id", UUID.class),
                        rs.getLong("project_revision"),
                        rs.getString("reason"),
                        rs.getString("label"),
                        rs.getInt("payload_bytes"),
                        instant(rs, "created_at"),
                        parse(rs.getString("payload"))))
                .optional();
    }

    @Override
    public SnapshotSummary createSnapshot(UUID workspaceId, UUID projectId, String reason, String label) {
        return jdbcClient.sql("""
                insert into workbench_snapshot (
                    id, project_id, project_revision, reason, label, payload, payload_bytes
                )
                select gen_random_uuid(), p.id, p.revision, :reason, :label, d.payload, d.payload_bytes
                  from workbench_project p
                  join workbench_document d on d.project_id = p.id
                 where p.id = :projectId and p.workspace_id = :workspaceId
                returning
                """ + SNAPSHOT_COLUMNS)
                .param("projectId", projectId)
                .param("workspaceId", workspaceId)
                .param("reason", reason)
                .param("label", label == null ? "" : label)
                .query(this::mapSnapshot)
                .optional()
                .orElseThrow(ApiException::notFound);
    }

    @Override
    public SaveWorkbenchDocumentResponse restoreSnapshot(UUID workspaceId, UUID projectId, UUID snapshotId,
                                                          RestoreSnapshotRequest request) {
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
        if ("archived".equals(current.status())) throw projectArchived(current.revision());
        if (current.revision() != request.baseRevision()) throw versionConflict(current.revision());
        SnapshotDetail snapshot = findSnapshot(workspaceId, projectId, snapshotId)
                .orElseThrow(ApiException::notFound);
        jdbcClient.sql("""
                insert into workbench_snapshot (
                    id, project_id, project_revision, reason, label, payload, payload_bytes
                )
                select gen_random_uuid(), :projectId, :projectRevision, 'pre_restore', '恢复前自动快照',
                       d.payload, d.payload_bytes
                  from workbench_document d
                 where d.project_id = :projectId
                """)
                .param("projectId", projectId)
                .param("projectRevision", current.revision())
                .update();
        int restored = jdbcClient.sql("""
                update workbench_document d
                   set payload = s.payload,
                       payload_bytes = s.payload_bytes,
                       updated_at = now()
                  from workbench_snapshot s
                 where d.project_id = :projectId
                   and s.id = :snapshotId
                   and s.project_id = d.project_id
                """)
                .param("projectId", projectId)
                .param("snapshotId", snapshot.id())
                .update();
        if (restored == 0) throw ApiException.notFound();
        jdbcClient.sql("""
                update workbench_project
                   set revision = revision + 1, updated_at = now()
                 where id = :projectId and workspace_id = :workspaceId
                """)
                .param("projectId", projectId)
                .param("workspaceId", workspaceId)
                .update();
        WorkbenchProjectSummary restoredProject = findByIdAndWorkspace(workspaceId, projectId)
                .orElseThrow(ApiException::notFound);
        return new SaveWorkbenchDocumentResponse(restoredProject.id(), restoredProject.revision(),
                restoredProject.updatedAt());
    }

    private void maybeCreateAutoSnapshot(UUID projectId, long projectRevision) {
        jdbcClient.sql("""
                insert into workbench_snapshot (
                    id, project_id, project_revision, reason, label, payload, payload_bytes
                )
                select gen_random_uuid(), :projectId, :projectRevision, 'auto', '自动快照',
                       d.payload, d.payload_bytes
                  from workbench_document d
                 where d.project_id = :projectId
                   and not exists (
                       select 1 from workbench_snapshot s
                        where s.project_id = :projectId
                          and s.reason = 'auto'
                          and s.created_at > now() - interval '30 minutes'
                   )
                """)
                .param("projectId", projectId)
                .param("projectRevision", projectRevision)
                .update();
        jdbcClient.sql("""
                delete from workbench_snapshot
                 where project_id = :projectId
                   and reason = 'auto'
                   and id in (
                       select id from (
                           select id, created_at,
                                  row_number() over (order by created_at desc) as rn
                             from workbench_snapshot
                            where project_id = :projectId and reason = 'auto'
                       ) ranked
                        where ranked.rn > 50
                           or ranked.created_at < now() - interval '30 days'
                   )
                """)
                .param("projectId", projectId)
                .update();
    }

    private SnapshotSummary mapSnapshot(ResultSet rs, int rowNum) throws SQLException {
        return new SnapshotSummary(
                rs.getObject("id", UUID.class),
                rs.getObject("project_id", UUID.class),
                rs.getLong("project_revision"),
                rs.getString("reason"),
                rs.getString("label"),
                rs.getInt("payload_bytes"),
                instant(rs, "created_at")
        );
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
