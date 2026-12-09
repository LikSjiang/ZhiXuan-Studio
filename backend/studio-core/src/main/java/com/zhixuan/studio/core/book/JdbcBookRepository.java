package com.zhixuan.studio.core.book;

import com.zhixuan.studio.api.book.model.BookSummary;
import com.zhixuan.studio.api.book.repository.BookRepository;
import com.zhixuan.studio.common.error.ApiException;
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
            b.id, b.workspace_id, b.title, b.status, b.version, b.timeline_revision,
            b.updated_at,
            (select count(*) from chapter c where c.book_id = b.id and c.deleted_at is null) as chapter_count,
            (select coalesce(sum(c.word_count), 0) from chapter c where c.book_id = b.id and c.deleted_at is null) as word_count
            """;

    private final JdbcClient jdbcClient;

    public JdbcBookRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<BookSummary> listByWorkspace(UUID workspaceId) {
        return jdbcClient.sql("select " + COLUMNS + " from book b where b.workspace_id = :workspaceId order by b.updated_at desc")
                .param("workspaceId", workspaceId)
                .query(this::map)
                .list();
    }

    @Override
    public BookSummary create(UUID workspaceId, String title) {
        UUID id = UUID.randomUUID();
        jdbcClient.sql("""
                insert into book (id, workspace_id, title, status)
                values (:id, :workspaceId, :title, 'active')
                """)
                .param("id", id)
                .param("workspaceId", workspaceId)
                .param("title", title)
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
