package com.zhixuan.studio.core.book;

import com.zhixuan.studio.api.book.model.BookDetail;
import com.zhixuan.studio.api.book.model.BookSummary;
import com.zhixuan.studio.api.book.repository.BookRepository;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcBookRepository implements BookRepository {

    private static final String COLUMNS = """
            b.id, b.workspace_id, b.title, b.description, b.cover_attachment_id, b.status, b.version,
            b.timeline_revision, b.updated_at,
            (select count(*) from chapter c where c.book_id = b.id and c.deleted_at is null) as chapter_count,
            (select coalesce(sum(c.word_count), 0) from chapter c where c.book_id = b.id and c.deleted_at is null) as word_count
            """;

    private final JdbcClient jdbcClient;

    public JdbcBookRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<BookSummary> listByWorkspace(UUID workspaceId, boolean includeArchived, String cursor, int limit) {
        int offset = parseOffset(cursor);
        String archivedClause = includeArchived ? "" : " and b.status = 'active'";
        return jdbcClient.sql("select " + COLUMNS + " from book b where b.workspace_id = :workspaceId"
                        + archivedClause + " order by b.updated_at desc, b.id limit :limit offset :offset")
                .param("workspaceId", workspaceId)
                .param("limit", limit)
                .param("offset", offset)
                .query(this::map)
                .list();
    }

    @Override
    public BookSummary create(UUID workspaceId, String title, String description, UUID coverAttachmentId) {
        UUID id = UUID.randomUUID();
        jdbcClient.sql("""
                insert into book (id, workspace_id, title, description, cover_attachment_id, status)
                values (:id, :workspaceId, :title, :description, :coverAttachmentId, 'active')
                """)
                .param("id", id)
                .param("workspaceId", workspaceId)
                .param("title", title)
                .param("description", description == null ? "" : description)
                .param("coverAttachmentId", coverAttachmentId)
                .update();
        return findByIdAndWorkspace(workspaceId, id).orElseThrow(ApiException::notFound);
    }

    @Override
    public Optional<BookSummary> findByIdAndWorkspace(UUID workspaceId, UUID bookId) {
        return jdbcClient.sql("select " + COLUMNS + " from book b where b.id = :bookId and b.workspace_id = :workspaceId")
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query(this::map)
                .optional();
    }

    @Override
    public Optional<BookDetail> findDetailByIdAndWorkspace(UUID workspaceId, UUID bookId) {
        return jdbcClient.sql("""
                        select b.id, b.workspace_id, b.title, b.description, b.cover_attachment_id, b.status,
                               b.version, b.timeline_revision, b.data_schema_version, b.created_at, b.updated_at,
                               (select count(*) from chapter c where c.book_id = b.id and c.deleted_at is null) as chapter_count,
                               (select coalesce(sum(c.word_count), 0) from chapter c where c.book_id = b.id and c.deleted_at is null) as word_count
                        from book b where b.id = :bookId and b.workspace_id = :workspaceId
                        """)
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query((rs, rowNum) -> new BookDetail(
                        rs.getObject("id", UUID.class),
                        rs.getObject("workspace_id", UUID.class),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getObject("cover_attachment_id", UUID.class),
                        rs.getString("status"),
                        rs.getLong("version"),
                        rs.getLong("timeline_revision"),
                        rs.getInt("chapter_count"),
                        rs.getInt("word_count"),
                        rs.getTimestamp("updated_at").toInstant(),
                        rs.getInt("data_schema_version"),
                        rs.getTimestamp("created_at").toInstant(),
                        workspaceId))
                .optional();
    }

    @Override
    public BookDetail update(UUID workspaceId, UUID bookId, String title, String description, UUID coverAttachmentId,
                             String status, long baseVersion) {
        BookDetail current = findDetailByIdAndWorkspace(workspaceId, bookId).orElseThrow(ApiException::notFound);
        String nextTitle = title == null ? current.title() : title.trim();
        String nextDescription = description == null ? current.description() : description;
        UUID nextCover = coverAttachmentId == null ? current.coverAttachmentId() : coverAttachmentId;
        String nextStatus = status == null ? current.status() : status;
        if (!"active".equals(nextStatus) && !"archived".equals(nextStatus)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Unsupported book status");
        }
        int changed = jdbcClient.sql("""
                        update book set title = :title, description = :description, cover_attachment_id = :coverAttachmentId,
                                         status = :status, version = version + 1, updated_at = now()
                        where id = :bookId and workspace_id = :workspaceId and version = :baseVersion
                        """)
                .param("title", nextTitle)
                .param("description", nextDescription)
                .param("coverAttachmentId", nextCover)
                .param("status", nextStatus)
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .param("baseVersion", baseVersion)
                .update();
        if (changed == 0) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT, "Book changed since the requested version");
        }
        return findDetailByIdAndWorkspace(workspaceId, bookId).orElseThrow(ApiException::notFound);
    }

    private BookSummary map(ResultSet rs, int rowNum) throws SQLException {
        java.sql.Timestamp updatedAt = rs.getTimestamp("updated_at");
        Instant instant = updatedAt == null ? Instant.EPOCH : updatedAt.toInstant();
        return new BookSummary(
                rs.getObject("id", UUID.class),
                rs.getObject("workspace_id", UUID.class),
                rs.getString("title"),
                rs.getString("description"),
                rs.getObject("cover_attachment_id", UUID.class),
                rs.getString("status"),
                rs.getLong("version"),
                rs.getLong("timeline_revision"),
                rs.getInt("chapter_count"),
                rs.getInt("word_count"),
                instant);
    }

    private static int parseOffset(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(cursor));
        } catch (NumberFormatException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Invalid cursor");
        }
    }
}
