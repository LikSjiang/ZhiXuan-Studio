package com.zhixuan.studio.core.chapter;

import com.zhixuan.studio.api.chapter.model.ChapterModels.Chapter;
import com.zhixuan.studio.api.chapter.model.ChapterModels.ChapterSummary;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentContent;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Preview;
import com.zhixuan.studio.api.chapter.model.ChapterModels.PreviewChange;
import com.zhixuan.studio.api.chapter.model.ChapterModels.RecycleEntry;
import com.zhixuan.studio.api.chapter.repository.ChapterRepository;
import com.zhixuan.studio.api.chapter.repository.DocumentRepository;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.core.jdbc.JdbcTime;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcChapterRepository implements ChapterRepository {

    private static final String SUMMARY_COLUMNS = """
            c.id, c.book_id, c.title, c.position, c.version, c.word_count, c.deleted_at, c.updated_at,
            d.version as document_version
            """;

    private final JdbcClient jdbcClient;
    private final DocumentRepository documentRepository;

    public JdbcChapterRepository(JdbcClient jdbcClient, DocumentRepository documentRepository) {
        this.jdbcClient = jdbcClient;
        this.documentRepository = documentRepository;
    }

    @Override
    public List<ChapterSummary> list(UUID workspaceId, UUID bookId, Long cursor, int limit, boolean includeDeleted) {
        int offset = cursor == null ? 0 : Math.toIntExact(cursor);
        String deletedClause = includeDeleted ? "" : "and c.deleted_at is null";
        return jdbcClient.sql(("select " + SUMMARY_COLUMNS + """
                        from chapter c
                        join book b on b.id = c.book_id and b.workspace_id = :workspaceId
                        left join document d on d.chapter_id = c.id
                        where c.book_id = :bookId
                        %s
                        order by c.position, c.id
                        limit :limit offset :offset
                        """).formatted(deletedClause))
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("limit", limit)
                .param("offset", offset)
                .query(this::mapSummary)
                .list();
    }

    @Override
    public Optional<Chapter> find(UUID workspaceId, UUID bookId, UUID chapterId) {
        Optional<ChapterSummary> summary = jdbcClient.sql("select " + SUMMARY_COLUMNS + """
                        from chapter c
                        join book b on b.id = c.book_id and b.workspace_id = :workspaceId
                        left join document d on d.chapter_id = c.id
                        where c.id = :chapterId and c.book_id = :bookId
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .query(this::mapSummary)
                .optional();
        return summary.map(value -> {
            DocumentContent document = documentRepository.findByChapter(workspaceId, bookId, chapterId)
                    .orElseThrow(ApiException::notFound);
            List<UUID> outlineLinks = jdbcClient.sql("""
                            select id from outline_node
                            where workspace_id = :workspaceId and book_id = :bookId and chapter_id = :chapterId
                              and deleted_at is null
                            order by position, id
                            """)
                    .param("workspaceId", workspaceId)
                    .param("bookId", bookId)
                    .param("chapterId", chapterId)
                    .query(UUID.class)
                    .list();
            return new Chapter(value.id(), value.bookId(), value.title(), value.positionKey(), value.version(),
                    value.documentVersion(), value.wordCount(), value.deleted(), value.updatedAt(), document, outlineLinks);
        });
    }

    @Override
    public Chapter create(UUID workspaceId, UUID bookId, String title, UUID afterChapterId, long baseTimelineRevision) {
        long currentTimeline = timelineRevision(workspaceId, bookId);
        if (currentTimeline != baseTimelineRevision) {
            throw versionConflict("Book timeline changed since the requested revision");
        }
        int position;
        if (afterChapterId == null) {
            position = jdbcClient.sql("select coalesce(max(position), 0) + 1 from chapter where book_id = :bookId")
                    .param("bookId", bookId)
                    .query(Integer.class)
                    .single();
        } else {
            int afterPosition = jdbcClient.sql("""
                            select position from chapter
                            where id = :chapterId and book_id = :bookId and deleted_at is null
                            """)
                    .param("chapterId", afterChapterId)
                    .param("bookId", bookId)
                    .query(Integer.class)
                    .optional()
                    .orElseThrow(ApiException::notFound);
            position = afterPosition + 1;
            jdbcClient.sql("""
                            update chapter set position = position + 1000000
                            where book_id = :bookId and position >= :position and deleted_at is null
                            """)
                    .param("bookId", bookId)
                    .param("position", position)
                    .update();
            jdbcClient.sql("""
                            update chapter set position = position - 999999
                            where book_id = :bookId and position >= :shifted and deleted_at is null
                            """)
                    .param("bookId", bookId)
                    .param("shifted", position + 1000000)
                    .update();
        }
        UUID chapterId = UUID.randomUUID();
        jdbcClient.sql("""
                        insert into chapter (id, book_id, title, position)
                        values (:id, :bookId, :title, :position)
                        """)
                .param("id", chapterId)
                .param("bookId", bookId)
                .param("title", title.trim())
                .param("position", position)
                .update();
        jdbcClient.sql("""
                        insert into document (workspace_id, book_id, chapter_id, canonical_doc)
                        values (:workspaceId, :bookId, :chapterId, '{"format":"zx-canonical","formatVersion":1,"blocks":[]}'::jsonb)
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .update();
        incrementTimelineRevision(workspaceId, bookId);
        return find(workspaceId, bookId, chapterId).orElseThrow(ApiException::notFound);
    }

    @Override
    public Chapter rename(UUID workspaceId, UUID bookId, UUID chapterId, String title, long baseVersion) {
        int changed = jdbcClient.sql("""
                        update chapter set title = :title, version = version + 1, updated_at = now()
                        where id = :chapterId and book_id = :bookId and deleted_at is null
                          and version = :baseVersion
                          and exists (select 1 from book b where b.id = :bookId and b.workspace_id = :workspaceId)
                        """)
                .param("title", title.trim())
                .param("chapterId", chapterId)
                .param("bookId", bookId)
                .param("baseVersion", baseVersion)
                .param("workspaceId", workspaceId)
                .update();
        if (changed == 0) {
            throw versionConflict("Chapter changed since the requested version");
        }
        return find(workspaceId, bookId, chapterId).orElseThrow(ApiException::notFound);
    }

    @Override
    public void softDelete(UUID workspaceId, UUID bookId, UUID chapterId) {
        int changed = jdbcClient.sql("""
                        update chapter set deleted_at = now(), version = version + 1, updated_at = now()
                        where id = :chapterId and book_id = :bookId and deleted_at is null
                          and exists (select 1 from book b where b.id = :bookId and b.workspace_id = :workspaceId)
                        """)
                .param("chapterId", chapterId)
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .update();
        if (changed == 0) {
            throw ApiException.notFound();
        }
    }

    @Override
    public void restore(UUID workspaceId, UUID bookId, UUID chapterId, boolean reassignPosition) {
        Integer currentPosition = jdbcClient.sql("""
                        select position from chapter
                        where id = :chapterId and book_id = :bookId
                          and exists (select 1 from book b where b.id = :bookId and b.workspace_id = :workspaceId)
                        """)
                .param("chapterId", chapterId)
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query(Integer.class)
                .optional()
                .orElseThrow(ApiException::notFound);
        boolean occupied = jdbcClient.sql("""
                        select exists(select 1 from chapter
                                      where book_id = :bookId and position = :position
                                        and deleted_at is null and id <> :chapterId)
                        """)
                .param("bookId", bookId)
                .param("position", currentPosition)
                .param("chapterId", chapterId)
                .query(Boolean.class)
                .single();
        if (occupied && !reassignPosition) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                    "Original chapter position is occupied; acknowledge position reassignment");
        }
        int position = currentPosition;
        if (occupied) {
            position = jdbcClient.sql("select coalesce(max(position), 0) + 1 from chapter where book_id = :bookId")
                    .param("bookId", bookId)
                    .query(Integer.class)
                    .single();
        }
        jdbcClient.sql("""
                        update chapter set deleted_at = null, position = :position, version = version + 1, updated_at = now()
                        where id = :chapterId and book_id = :bookId
                        """)
                .param("position", position)
                .param("chapterId", chapterId)
                .param("bookId", bookId)
                .update();
    }

    @Override
    public long timelineRevision(UUID workspaceId, UUID bookId) {
        return jdbcClient.sql("select timeline_revision from book where id = :bookId and workspace_id = :workspaceId")
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query(Long.class)
                .optional()
                .orElseThrow(ApiException::notFound);
    }

    @Override
    public void incrementTimelineRevision(UUID workspaceId, UUID bookId) {
        jdbcClient.sql("""
                        update book set timeline_revision = timeline_revision + 1, updated_at = now()
                        where id = :bookId and workspace_id = :workspaceId
                        """)
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .update();
    }

    @Override
    public RecycleEntry insertRecycle(UUID workspaceId, UUID bookId, UUID chapterId, Instant purgeAt) {
        String title = jdbcClient.sql("select title from chapter where id = :chapterId and book_id = :bookId")
                .param("chapterId", chapterId)
                .param("bookId", bookId)
                .query(String.class)
                .single();
        UUID id = UUID.randomUUID();
        jdbcClient.sql("""
                        insert into recycle_entry (id, workspace_id, book_id, entity_type, entity_id, title, purge_at)
                        values (:id, :workspaceId, :bookId, 'chapter', :chapterId, :title, :purgeAt)
                        on conflict (book_id, entity_type, entity_id) do update
                        set deleted_at = now(), purge_at = excluded.purge_at, restorable = true, restored_at = null
                        returning id
                        """)
                .param("id", id)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .param("title", title)
                .param("purgeAt", JdbcTime.utc(purgeAt))
                .query(UUID.class)
                .single();
        return jdbcClient.sql("""
                        select id, book_id, entity_type, entity_id, title, deleted_at, purge_at,
                               (restored_at is null and purge_at > now()) as restorable
                        from recycle_entry
                        where book_id = :bookId and entity_type = 'chapter' and entity_id = :chapterId
                        """)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .query(this::mapRecycle)
                .single();
    }

    @Override
    public Optional<RecycleEntry> findRecycle(UUID workspaceId, UUID bookId, UUID entryId) {
        return jdbcClient.sql("""
                        select r.id, r.book_id, r.entity_type, r.entity_id, r.title, r.deleted_at, r.purge_at,
                               (r.restored_at is null and r.purge_at > now()) as restorable
                        from recycle_entry r
                        join book b on b.id = r.book_id and b.workspace_id = :workspaceId
                        where r.id = :entryId and r.book_id = :bookId
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("entryId", entryId)
                .query(this::mapRecycle)
                .optional();
    }

    @Override
    public void markRecycleRestored(UUID workspaceId, UUID bookId, UUID entryId) {
        jdbcClient.sql("""
                        update recycle_entry set restorable = false, restored_at = now()
                        where id = :entryId and book_id = :bookId
                          and exists (select 1 from book b where b.id = :bookId and b.workspace_id = :workspaceId)
                        """)
                .param("entryId", entryId)
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .update();
    }

    @Override
    public List<RecycleEntry> listRecycle(UUID workspaceId, UUID bookId, Long cursor, int limit, boolean includeExpired) {
        int offset = cursor == null ? 0 : Math.toIntExact(cursor);
        String expiryClause = includeExpired ? "" : "and r.purge_at > now()";
        return jdbcClient.sql("""
                        select r.id, r.book_id, r.entity_type, r.entity_id, r.title, r.deleted_at, r.purge_at,
                               (r.restored_at is null and r.purge_at > now()) as restorable
                        from recycle_entry r
                        join book b on b.id = r.book_id and b.workspace_id = :workspaceId
                        where r.book_id = :bookId and r.restored_at is null
                        %s
                        order by r.deleted_at desc
                        limit :limit offset :offset
                        """.formatted(expiryClause))
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("limit", limit)
                .param("offset", offset)
                .query(this::mapRecycle)
                .list();
    }

    @Override
    public Preview createDeletePreview(UUID workspaceId, UUID bookId, UUID chapterId, long baseTimelineRevision,
                                       Instant expiresAt) {
        long currentTimeline = timelineRevision(workspaceId, bookId);
        if (currentTimeline != baseTimelineRevision) {
            throw versionConflict("Book timeline changed since the requested revision");
        }
        ChapterSummary chapter = findSummary(workspaceId, bookId, chapterId).orElseThrow(ApiException::notFound);
        String fingerprint = sha256(chapterId + ":" + chapter.version() + ":" + currentTimeline);
        UUID previewId = UUID.randomUUID();
        jdbcClient.sql("""
                        insert into chapter_delete_preview
                            (id, workspace_id, book_id, chapter_id, fingerprint, base_timeline_revision, status,
                             changes, issues, expires_at)
                        values (:id, :workspaceId, :bookId, :chapterId, :fingerprint, :baseTimelineRevision, 'READY',
                                :changes::jsonb, '[]'::jsonb, :expiresAt)
                        """)
                .param("id", previewId)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .param("fingerprint", fingerprint)
                .param("baseTimelineRevision", currentTimeline)
                .param("changes", "[{\"kind\":\"delete\",\"objectType\":\"chapter\",\"objectId\":\"" + chapterId + "\"}]")
                .param("expiresAt", JdbcTime.utc(expiresAt))
                .update();
        return new Preview(previewId, "READY", currentTimeline, fingerprint, expiresAt,
                List.of(new PreviewChange("delete", "chapter", chapterId, chapter, null)), List.of());
    }

    @Override
    public Preview requireDeletePreview(UUID workspaceId, UUID bookId, UUID previewId) {
        return jdbcClient.sql("""
                        select p.id, p.fingerprint, p.base_timeline_revision, p.status, p.expires_at,
                               p.chapter_id, c.title
                        from chapter_delete_preview p
                        join chapter c on c.id = p.chapter_id and c.book_id = p.book_id
                        join book b on b.id = p.book_id and b.workspace_id = :workspaceId
                        where p.id = :previewId and p.book_id = :bookId
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("previewId", previewId)
                .query((rs, rowNum) -> new Preview(
                        rs.getObject("id", UUID.class),
                        rs.getTimestamp("expires_at").toInstant().isBefore(Instant.now()) ? "STALE" : rs.getString("status"),
                        rs.getLong("base_timeline_revision"),
                        rs.getString("fingerprint"),
                        rs.getTimestamp("expires_at").toInstant(),
                        List.of(new PreviewChange("delete", "chapter", rs.getObject("chapter_id", UUID.class),
                                rs.getString("title"), null)),
                        List.of()))
                .optional()
                .orElseThrow(ApiException::notFound);
    }

    private Optional<ChapterSummary> findSummary(UUID workspaceId, UUID bookId, UUID chapterId) {
        return jdbcClient.sql("select " + SUMMARY_COLUMNS + """
                        from chapter c
                        join book b on b.id = c.book_id and b.workspace_id = :workspaceId
                        left join document d on d.chapter_id = c.id
                        where c.id = :chapterId and c.book_id = :bookId and c.deleted_at is null
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .query(this::mapSummary)
                .optional();
    }

    private ChapterSummary mapSummary(ResultSet rs, int rowNum) throws SQLException {
        Long documentVersion = rs.getObject("document_version", Long.class);
        return new ChapterSummary(
                rs.getObject("id", UUID.class),
                rs.getObject("book_id", UUID.class),
                rs.getString("title"),
                Integer.toString(rs.getInt("position")),
                rs.getLong("version"),
                documentVersion,
                rs.getInt("word_count"),
                rs.getTimestamp("deleted_at") != null,
                rs.getTimestamp("updated_at").toInstant());
    }

    private RecycleEntry mapRecycle(ResultSet rs, int rowNum) throws SQLException {
        return new RecycleEntry(
                rs.getObject("id", UUID.class),
                rs.getObject("book_id", UUID.class),
                rs.getString("entity_type"),
                rs.getObject("entity_id", UUID.class),
                rs.getString("title"),
                rs.getTimestamp("deleted_at").toInstant(),
                rs.getTimestamp("purge_at").toInstant(),
                rs.getBoolean("restorable"));
    }

    private static ApiException versionConflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT, message);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
