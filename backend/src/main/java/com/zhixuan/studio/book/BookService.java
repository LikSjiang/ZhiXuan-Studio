package com.zhixuan.studio.book;

import com.zhixuan.studio.api.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class BookService {

    private static final String COLUMNS = """
            b.id, b.workspace_id, b.title, b.status, b.version, b.timeline_revision,
            b.updated_at,
            (select count(*) from chapter c where c.book_id = b.id and c.deleted_at is null) as chapter_count,
            (select coalesce(sum(c.word_count), 0) from chapter c where c.book_id = b.id and c.deleted_at is null) as word_count
            """;

    private final JdbcClient jdbcClient;

    public BookService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<BookSummary> list(UUID workspaceId) {
        return jdbcClient.sql("select " + COLUMNS + " from book b where b.workspace_id = :workspaceId order by b.updated_at desc")
                .param("workspaceId", workspaceId)
                .query(this::map)
                .list();
    }

    public BookSummary create(UUID workspaceId, String title) {
        UUID id = UUID.randomUUID();
        jdbcClient.sql("""
                insert into book (id, workspace_id, title, status)
                values (:id, :workspaceId, :title, 'active')
                """)
                .param("id", id)
                .param("workspaceId", workspaceId)
                .param("title", title.trim())
                .update();
        return require(workspaceId, id);
    }

    public WorkspaceSummary ensureWorkspace(UUID ownerId) {
        return jdbcClient.sql("select id, owner_id, name from workspace where owner_id = :ownerId and is_active")
                .param("ownerId", ownerId)
                .query((rs, rowNum) -> new WorkspaceSummary(
                        rs.getObject("id", UUID.class),
                        rs.getObject("owner_id", UUID.class),
                        rs.getString("name")))
                .optional()
                .orElseGet(() -> createWorkspace(ownerId));
    }

    private WorkspaceSummary createWorkspace(UUID ownerId) {
        UUID id = UUID.randomUUID();
        jdbcClient.sql("""
                insert into workspace (id, owner_id, name, is_active)
                values (:id, :ownerId, '我的工作区', true)
                """)
                .param("id", id)
                .param("ownerId", ownerId)
                .update();
        return new WorkspaceSummary(id, ownerId, "我的工作区");
    }

    public record WorkspaceSummary(UUID id, UUID ownerId, String name) {
    }

    // Cross-workspace and unknown ids are indistinguishable on purpose: no existence leak.
    public BookSummary require(UUID workspaceId, UUID bookId) {
        return jdbcClient.sql("select " + COLUMNS + " from book b where b.id = :bookId and b.workspace_id = :workspaceId")
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query(this::map)
                .optional()
                .orElseThrow(ApiException::notFound);
    }

    private BookSummary map(ResultSet rs, int rowNum) throws SQLException {
        java.sql.Timestamp updatedAt = rs.getTimestamp("updated_at");
        Instant instant = updatedAt == null ? Instant.EPOCH : updatedAt.toInstant();
        return new BookSummary(
                rs.getObject("id", UUID.class),
                rs.getObject("workspace_id", UUID.class),
                rs.getString("title"),
                rs.getString("status"),
                rs.getLong("version"),
                rs.getLong("timeline_revision"),
                rs.getInt("chapter_count"),
                rs.getInt("word_count"),
                instant);
    }
}
