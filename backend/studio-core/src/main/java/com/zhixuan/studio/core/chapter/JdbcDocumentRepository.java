package com.zhixuan.studio.core.chapter;

import com.zhixuan.studio.api.chapter.model.ChapterModels.CanonicalDocument;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentContent;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentRevision;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentRevisionDetail;
import com.zhixuan.studio.api.chapter.model.ChapterModels.SaveResult;
import com.zhixuan.studio.api.chapter.repository.DocumentRepository;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.core.jdbc.JdbcTime;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcDocumentRepository implements DocumentRepository {

    private final JdbcClient jdbcClient;
    private final CanonicalDocuments documents;

    public JdbcDocumentRepository(JdbcClient jdbcClient, CanonicalDocuments documents) {
        this.jdbcClient = jdbcClient;
        this.documents = documents;
    }

    @Override
    public Optional<DocumentContent> findByChapter(UUID workspaceId, UUID bookId, UUID chapterId) {
        return jdbcClient.sql("""
                        select id, version, canonical_doc from document
                        where workspace_id = :workspaceId and book_id = :bookId and chapter_id = :chapterId
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .query((rs, rowNum) -> new DocumentContent(
                        rs.getObject("id", UUID.class),
                        rs.getLong("version"),
                        documents.parse(rs.getString("canonical_doc"))))
                .optional();
    }

    @Override
    public SaveResult save(UUID workspaceId, UUID bookId, UUID chapterId, long baseVersion,
                           CanonicalDocument document, String saveReason, boolean createRevision) {
        DocumentRow row = jdbcClient.sql("""
                        select id, version from document
                        where workspace_id = :workspaceId and book_id = :bookId and chapter_id = :chapterId
                        for update
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .query((rs, rowNum) -> new DocumentRow(rs.getObject("id", UUID.class), rs.getLong("version")))
                .optional()
                .orElseThrow(ApiException::notFound);
        if (row.version() != baseVersion) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                    "Document changed since the requested version");
        }
        CanonicalDocument normalized = documents.normalize(document);
        long nextVersion = row.version() + 1;
        UUID revisionId = null;
        String canonicalJson = documents.json(normalized);
        if (createRevision) {
            UUID parentId = latestRevision(workspaceId, bookId, chapterId).map(DocumentRevision::id).orElse(null);
            revisionId = UUID.randomUUID();
            Instant now = Instant.now();
            jdbcClient.sql("""
                            insert into document_revision
                                (id, workspace_id, book_id, chapter_id, document_id, parent_revision_id,
                                 canonical_doc, plain_text, content_hash, byte_size, pinned, save_reason, purge_after)
                            values (:id, :workspaceId, :bookId, :chapterId, :documentId, :parentRevisionId,
                                    :canonicalDoc::jsonb, :plainText, :contentHash, :byteSize, false, :saveReason, :purgeAfter)
                            """)
                    .param("id", revisionId)
                    .param("workspaceId", workspaceId)
                    .param("bookId", bookId)
                    .param("chapterId", chapterId)
                    .param("documentId", row.id())
                    .param("parentRevisionId", parentId)
                    .param("canonicalDoc", canonicalJson)
                    .param("plainText", normalized.plainText())
                    .param("contentHash", documents.hash(normalized))
                    .param("byteSize", canonicalJson.getBytes(java.nio.charset.StandardCharsets.UTF_8).length)
                    .param("saveReason", saveReason)
                    .param("purgeAfter", JdbcTime.utc(now.plus(30, ChronoUnit.DAYS)))
                    .update();
        }
        jdbcClient.sql("""
                        update document set canonical_doc = :canonicalDoc::jsonb, plain_text = :plainText,
                                            version = :version, current_revision_id = coalesce(:revisionId, current_revision_id),
                                            updated_at = now()
                        where id = :documentId
                        """)
                .param("canonicalDoc", canonicalJson)
                .param("plainText", normalized.plainText())
                .param("version", nextVersion)
                .param("revisionId", revisionId)
                .param("documentId", row.id())
                .update();
        jdbcClient.sql("""
                        update chapter set word_count = :wordCount, updated_at = now()
                        where id = :chapterId and book_id = :bookId
                        """)
                .param("wordCount", documents.wordCount(normalized))
                .param("chapterId", chapterId)
                .param("bookId", bookId)
                .update();
        long timelineRevision = jdbcClient.sql("select timeline_revision from book where id = :bookId")
                .param("bookId", bookId)
                .query(Long.class)
                .single();
        return new SaveResult(row.id(), nextVersion, timelineRevision, revisionId);
    }

    @Override
    public List<DocumentRevision> listRevisions(UUID workspaceId, UUID bookId, UUID chapterId, Long cursor, int limit) {
        int offset = cursor == null ? 0 : Math.toIntExact(cursor);
        return jdbcClient.sql("""
                        select id, document_id, chapter_id, parent_revision_id, created_at, pinned, byte_size,
                               content_hash, purge_after, save_reason
                        from document_revision
                        where workspace_id = :workspaceId and book_id = :bookId and chapter_id = :chapterId
                          and (pinned or purge_after is null or purge_after > now())
                        order by created_at desc
                        limit :limit offset :offset
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .param("limit", limit)
                .param("offset", offset)
                .query(this::mapRevision)
                .list();
    }

    @Override
    public Optional<DocumentRevisionDetail> findRevision(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId) {
        Optional<DocumentRevisionDetail> found = jdbcClient.sql("""
                        select id, document_id, chapter_id, parent_revision_id, created_at, pinned, byte_size,
                               content_hash, purge_after, save_reason, canonical_doc
                        from document_revision
                        where workspace_id = :workspaceId and book_id = :bookId and chapter_id = :chapterId and id = :revisionId
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .param("revisionId", revisionId)
                .query((rs, rowNum) -> new DocumentRevisionDetail(
                        rs.getObject("id", UUID.class),
                        rs.getObject("document_id", UUID.class),
                        rs.getObject("chapter_id", UUID.class),
                        rs.getObject("parent_revision_id", UUID.class),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getBoolean("pinned"),
                        rs.getInt("byte_size"),
                        rs.getString("content_hash"),
                        instant(rs, "purge_after"),
                        rs.getString("save_reason"),
                        documents.parse(rs.getString("canonical_doc"))))
                .optional();
        found.ifPresent(revision -> {
            if (!revision.pinned() && revision.purgeAfter() != null && !revision.purgeAfter().isAfter(Instant.now())) {
                throw new ApiException(HttpStatus.GONE, ErrorCode.RETENTION_EXPIRED,
                        "Document revision has passed its retention period");
            }
        });
        return found;
    }

    @Override
    public DocumentRevision updatePin(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId, boolean pinned) {
        int changed = jdbcClient.sql("""
                        update document_revision set pinned = :pinned,
                            purge_after = case when :pinned then null else now() + interval '30 days' end
                        where workspace_id = :workspaceId and book_id = :bookId and chapter_id = :chapterId and id = :revisionId
                        """)
                .param("pinned", pinned)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .param("revisionId", revisionId)
                .update();
        if (changed == 0) {
            throw ApiException.notFound();
        }
        return findRevision(workspaceId, bookId, chapterId, revisionId)
                .map(detail -> new DocumentRevision(detail.id(), detail.documentId(), detail.chapterId(),
                        detail.parentRevisionId(), detail.createdAt(), detail.pinned(), detail.byteSize(),
                        detail.contentHash(), detail.purgeAfter(), detail.saveReason()))
                .orElseThrow(ApiException::notFound);
    }

    @Override
    public SaveResult restoreRevision(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId,
                                      long expectedVersion, boolean pinned) {
        DocumentRevisionDetail source = findRevision(workspaceId, bookId, chapterId, revisionId)
                .orElseThrow(ApiException::notFound);
        if (pinned) {
            updatePin(workspaceId, bookId, chapterId, revisionId, true);
        }
        return save(workspaceId, bookId, chapterId, expectedVersion, source.canonicalDoc(), "restore", true);
    }

    @Override
    public Optional<DocumentRevision> latestRevision(UUID workspaceId, UUID bookId, UUID chapterId) {
        return jdbcClient.sql("""
                        select id, document_id, chapter_id, parent_revision_id, created_at, pinned, byte_size,
                               content_hash, purge_after, save_reason
                        from document_revision
                        where workspace_id = :workspaceId and book_id = :bookId and chapter_id = :chapterId
                        order by created_at desc limit 1
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("chapterId", chapterId)
                .query(this::mapRevision)
                .optional();
    }

    private DocumentRevision mapRevision(ResultSet rs, int rowNum) throws SQLException {
        return new DocumentRevision(
                rs.getObject("id", UUID.class),
                rs.getObject("document_id", UUID.class),
                rs.getObject("chapter_id", UUID.class),
                rs.getObject("parent_revision_id", UUID.class),
                rs.getTimestamp("created_at").toInstant(),
                rs.getBoolean("pinned"),
                rs.getInt("byte_size"),
                rs.getString("content_hash"),
                instant(rs, "purge_after"),
                rs.getString("save_reason"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        java.sql.Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private record DocumentRow(UUID id, long version) {
    }
}
