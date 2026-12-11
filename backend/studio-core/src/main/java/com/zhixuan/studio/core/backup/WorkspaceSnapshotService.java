package com.zhixuan.studio.core.backup;

import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.core.jdbc.JdbcTime;
import com.zhixuan.studio.core.backup.WorkspaceSnapshot.BookSnapshot;
import com.zhixuan.studio.core.backup.WorkspaceSnapshot.ChapterSnapshot;
import com.zhixuan.studio.core.backup.WorkspaceSnapshot.DocumentSnapshot;
import com.zhixuan.studio.core.backup.WorkspaceSnapshot.OutlineSnapshot;
import com.zhixuan.studio.core.backup.WorkspaceSnapshot.RecycleSnapshot;
import com.zhixuan.studio.core.backup.WorkspaceSnapshot.RevisionSnapshot;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class WorkspaceSnapshotService {

    public static final int SNAPSHOT_SCHEMA_VERSION = 1;

    private final JdbcClient jdbcClient;
    private final JsonMapper jsonMapper;
    private final TransactionTemplate readSnapshot;
    private final TransactionTemplate importTransaction;

    public WorkspaceSnapshotService(JdbcClient jdbcClient, JsonMapper jsonMapper,
                                    PlatformTransactionManager transactionManager) {
        this.jdbcClient = jdbcClient;
        this.jsonMapper = jsonMapper;
        this.readSnapshot = new TransactionTemplate(transactionManager);
        this.readSnapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        this.readSnapshot.setReadOnly(true);
        this.importTransaction = new TransactionTemplate(transactionManager);
    }

    public WorkspaceSnapshot capture(UUID workspaceId) {
        WorkspaceSnapshot snapshot = readSnapshot.execute(status -> captureInTransaction(workspaceId));
        if (snapshot == null) {
            throw ApiException.notFound();
        }
        return snapshot;
    }

    public UUID importCopy(UUID ownerId, String name, WorkspaceSnapshot snapshot) {
        UUID workspaceId = UUID.randomUUID();
        jdbcClient.sql("""
                        insert into workspace (id, owner_id, name, is_active)
                        values (:id, :ownerId, :name, false)
                        """)
                .param("id", workspaceId)
                .param("ownerId", ownerId)
                .param("name", name)
                .update();
        try {
            importTransaction.executeWithoutResult(status -> importInTransaction(workspaceId, snapshot));
            return workspaceId;
        } catch (RuntimeException ex) {
            jdbcClient.sql("delete from workspace where id = :id and is_active = false")
                    .param("id", workspaceId)
                    .update();
            throw ex;
        }
    }

    private WorkspaceSnapshot captureInTransaction(UUID workspaceId) {
        String workspaceName = jdbcClient.sql("select name from workspace where id = :id")
                .param("id", workspaceId)
                .query(String.class)
                .optional()
                .orElseThrow(ApiException::notFound);
        List<UUID> bookIds = jdbcClient.sql("select id from book where workspace_id = :workspaceId order by created_at, id")
                .param("workspaceId", workspaceId)
                .query(UUID.class)
                .list();
        List<BookSnapshot> books = bookIds.stream().map(bookId -> captureBook(workspaceId, bookId)).toList();
        return new WorkspaceSnapshot(SNAPSHOT_SCHEMA_VERSION, Instant.now(), workspaceName, books);
    }

    private BookSnapshot captureBook(UUID workspaceId, UUID bookId) {
        BookRow book = jdbcClient.sql("""
                        select id, title, description, status, version, timeline_revision, data_schema_version,
                               created_at, updated_at
                        from book where id = :bookId and workspace_id = :workspaceId
                        """)
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query((rs, rowNum) -> new BookRow(
                        rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("description"),
                        rs.getString("status"), rs.getLong("version"), rs.getLong("timeline_revision"),
                        rs.getInt("data_schema_version"), instant(rs, "created_at"), instant(rs, "updated_at")))
                .single();
        List<ChapterSnapshot> chapters = jdbcClient.sql("""
                        select id, title, position, word_count, version, deleted_at, created_at, updated_at
                        from chapter where book_id = :bookId order by position, id
                        """)
                .param("bookId", bookId)
                .query((rs, rowNum) -> new ChapterSnapshot(
                        rs.getObject("id", UUID.class), rs.getString("title"), rs.getInt("position"),
                        rs.getInt("word_count"), rs.getLong("version"), instant(rs, "deleted_at"),
                        instant(rs, "created_at"), instant(rs, "updated_at")))
                .list();
        List<DocumentSnapshot> documents = jdbcClient.sql("""
                        select id, chapter_id, canonical_doc::text as canonical_doc, plain_text, version,
                               current_revision_id, created_at, updated_at
                        from document where book_id = :bookId order by created_at, id
                        """)
                .param("bookId", bookId)
                .query((rs, rowNum) -> new DocumentSnapshot(
                        rs.getObject("id", UUID.class), rs.getObject("chapter_id", UUID.class),
                        jsonMapper.readTree(rs.getString("canonical_doc")), rs.getString("plain_text"),
                        rs.getLong("version"), rs.getObject("current_revision_id", UUID.class),
                        instant(rs, "created_at"), instant(rs, "updated_at")))
                .list();
        List<RevisionSnapshot> revisions = jdbcClient.sql("""
                        select id, document_id, chapter_id, parent_revision_id, canonical_doc::text as canonical_doc,
                               plain_text, content_hash, byte_size, pinned, save_reason, purge_after, created_at
                        from document_revision where book_id = :bookId order by created_at, id
                        """)
                .param("bookId", bookId)
                .query((rs, rowNum) -> new RevisionSnapshot(
                        rs.getObject("id", UUID.class), rs.getObject("document_id", UUID.class),
                        rs.getObject("chapter_id", UUID.class), rs.getObject("parent_revision_id", UUID.class),
                        jsonMapper.readTree(rs.getString("canonical_doc")), rs.getString("plain_text"),
                        rs.getString("content_hash"), rs.getInt("byte_size"), rs.getBoolean("pinned"),
                        rs.getString("save_reason"), instant(rs, "purge_after"), instant(rs, "created_at")))
                .list();
        List<OutlineSnapshot> outlines = jdbcClient.sql("""
                        select n.id, n.parent_id, n.type, n.title, n.content, n.status,
                               array(select jsonb_array_elements_text(n.pacing_tags)) as pacing_tags,
                               n.chapter_id, n.position, n.version, n.deleted_at, n.created_at, n.updated_at
                        from outline_node n where n.book_id = :bookId order by n.position, n.id
                        """)
                .param("bookId", bookId)
                .query((rs, rowNum) -> new OutlineSnapshot(
                        rs.getObject("id", UUID.class), rs.getObject("parent_id", UUID.class), rs.getString("type"),
                        rs.getString("title"), rs.getString("content"), rs.getString("status"),
                        stringArray(rs, "pacing_tags"), rs.getObject("chapter_id", UUID.class),
                        rs.getInt("position"), rs.getLong("version"), instant(rs, "deleted_at"),
                        instant(rs, "created_at"), instant(rs, "updated_at")))
                .list();
        List<RecycleSnapshot> recycle = jdbcClient.sql("""
                        select entity_type, entity_id, title, deleted_at, purge_at, restorable, restored_at,
                               snapshot::text as snapshot
                        from recycle_entry where book_id = :bookId order by deleted_at, id
                        """)
                .param("bookId", bookId)
                .query((rs, rowNum) -> new RecycleSnapshot(
                        rs.getString("entity_type"), rs.getObject("entity_id", UUID.class), rs.getString("title"),
                        instant(rs, "deleted_at"), instant(rs, "purge_at"), rs.getBoolean("restorable"),
                        instant(rs, "restored_at"), jsonMapper.readTree(rs.getString("snapshot"))))
                .list();
        return new BookSnapshot(book.id(), book.title(), book.description(), book.status(), book.version(),
                book.timelineRevision(), book.dataSchemaVersion(), book.createdAt(), book.updatedAt(),
                chapters, documents, revisions, outlines, recycle);
    }

    private void importInTransaction(UUID targetWorkspaceId, WorkspaceSnapshot snapshot) {
        if (snapshot == null || snapshot.books() == null) {
            throw new IllegalArgumentException("Backup snapshot is empty");
        }
        for (BookSnapshot book : snapshot.books()) {
            UUID bookId = UUID.randomUUID();
            jdbcClient.sql("""
                            insert into book
                                (id, workspace_id, title, description, cover_attachment_id, status, version,
                                 timeline_revision, data_schema_version, created_at, updated_at)
                            values (:id, :workspaceId, :title, :description, null, :status, :version,
                                    :timelineRevision, :dataSchemaVersion, :createdAt, :updatedAt)
                            """)
                    .param("id", bookId)
                    .param("workspaceId", targetWorkspaceId)
                    .param("title", book.title())
                    .param("description", book.description() == null ? "" : book.description())
                    .param("status", book.status())
                    .param("version", book.version())
                    .param("timelineRevision", book.timelineRevision())
                    .param("dataSchemaVersion", book.dataSchemaVersion())
                    .param("createdAt", JdbcTime.utc(book.createdAt()))
                    .param("updatedAt", JdbcTime.utc(book.updatedAt()))
                    .update();
            Map<UUID, UUID> chapterIds = importChapters(targetWorkspaceId, bookId, book.chapters());
            Map<UUID, UUID> documentIds = importDocuments(targetWorkspaceId, bookId, book.documents(), chapterIds);
            Map<UUID, UUID> revisionIds = importRevisions(targetWorkspaceId, bookId, book.revisions(), chapterIds,
                    documentIds);
            updateCurrentRevisions(book.documents(), documentIds, revisionIds);
            Map<UUID, UUID> outlineIds = importOutlines(targetWorkspaceId, bookId, book.outlines(), chapterIds);
            importRecycle(targetWorkspaceId, bookId, book.recycle(), chapterIds, outlineIds);
        }
    }

    private Map<UUID, UUID> importChapters(UUID workspaceId, UUID bookId, List<ChapterSnapshot> chapters) {
        Map<UUID, UUID> ids = new HashMap<>();
        for (ChapterSnapshot chapter : chapters) {
            UUID id = UUID.randomUUID();
            ids.put(chapter.id(), id);
            jdbcClient.sql("""
                            insert into chapter
                                (id, book_id, title, position, word_count, version, deleted_at, created_at, updated_at)
                            values (:id, :bookId, :title, :position, :wordCount, :version, :deletedAt, :createdAt, :updatedAt)
                            """)
                    .param("id", id)
                    .param("bookId", bookId)
                    .param("title", chapter.title())
                    .param("position", chapter.position())
                    .param("wordCount", chapter.wordCount())
                    .param("version", chapter.version())
                    .param("deletedAt", JdbcTime.utc(chapter.deletedAt()))
                    .param("createdAt", JdbcTime.utc(chapter.createdAt()))
                    .param("updatedAt", JdbcTime.utc(chapter.updatedAt()))
                    .update();
        }
        return ids;
    }

    private Map<UUID, UUID> importDocuments(UUID workspaceId, UUID bookId, List<DocumentSnapshot> documents,
                                            Map<UUID, UUID> chapterIds) {
        Map<UUID, UUID> ids = new HashMap<>();
        for (DocumentSnapshot document : documents) {
            UUID chapterId = chapterIds.get(document.chapterId());
            if (chapterId == null) {
                continue;
            }
            UUID id = UUID.randomUUID();
            ids.put(document.id(), id);
            jdbcClient.sql("""
                            insert into document
                                (id, workspace_id, book_id, chapter_id, canonical_doc, plain_text, version,
                                 current_revision_id, created_at, updated_at)
                            values (:id, :workspaceId, :bookId, :chapterId, :canonicalDoc::jsonb, :plainText,
                                    :version, null, :createdAt, :updatedAt)
                            """)
                    .param("id", id)
                    .param("workspaceId", workspaceId)
                    .param("bookId", bookId)
                    .param("chapterId", chapterId)
                    .param("canonicalDoc", json(document.canonicalDoc()))
                    .param("plainText", document.plainText() == null ? "" : document.plainText())
                    .param("version", document.version())
                    .param("createdAt", JdbcTime.utc(document.createdAt()))
                    .param("updatedAt", JdbcTime.utc(document.updatedAt()))
                    .update();
        }
        return ids;
    }

    private Map<UUID, UUID> importRevisions(UUID workspaceId, UUID bookId, List<RevisionSnapshot> revisions,
                                            Map<UUID, UUID> chapterIds, Map<UUID, UUID> documentIds) {
        Map<UUID, UUID> ids = new HashMap<>();
        for (RevisionSnapshot revision : revisions) {
            UUID documentId = documentIds.get(revision.documentId());
            UUID chapterId = chapterIds.get(revision.chapterId());
            if (documentId == null || chapterId == null) {
                continue;
            }
            UUID id = UUID.randomUUID();
            ids.put(revision.id(), id);
            jdbcClient.sql("""
                            insert into document_revision
                                (id, workspace_id, book_id, chapter_id, document_id, parent_revision_id,
                                 canonical_doc, plain_text, content_hash, byte_size, pinned, save_reason,
                                 purge_after, created_at)
                            values (:id, :workspaceId, :bookId, :chapterId, :documentId, null,
                                    :canonicalDoc::jsonb, :plainText, :contentHash, :byteSize, :pinned,
                                    :saveReason, :purgeAfter, :createdAt)
                            """)
                    .param("id", id)
                    .param("workspaceId", workspaceId)
                    .param("bookId", bookId)
                    .param("chapterId", chapterId)
                    .param("documentId", documentId)
                    .param("canonicalDoc", json(revision.canonicalDoc()))
                    .param("plainText", revision.plainText() == null ? "" : revision.plainText())
                    .param("contentHash", revision.contentHash())
                    .param("byteSize", revision.byteSize())
                    .param("pinned", revision.pinned())
                    .param("saveReason", revision.saveReason())
                    .param("purgeAfter", JdbcTime.utc(revision.purgeAfter()))
                    .param("createdAt", JdbcTime.utc(revision.createdAt()))
                    .update();
        }
        for (RevisionSnapshot revision : revisions) {
            UUID id = ids.get(revision.id());
            UUID parentId = revision.parentRevisionId() == null ? null : ids.get(revision.parentRevisionId());
            if (id != null && parentId != null) {
                jdbcClient.sql("update document_revision set parent_revision_id = :parentId where id = :id")
                        .param("parentId", parentId)
                        .param("id", id)
                        .update();
            }
        }
        return ids;
    }

    private void updateCurrentRevisions(List<DocumentSnapshot> documents, Map<UUID, UUID> documentIds,
                                        Map<UUID, UUID> revisionIds) {
        for (DocumentSnapshot document : documents) {
            UUID documentId = documentIds.get(document.id());
            UUID revisionId = document.currentRevisionId() == null ? null : revisionIds.get(document.currentRevisionId());
            if (documentId != null && revisionId != null) {
                jdbcClient.sql("update document set current_revision_id = :revisionId where id = :documentId")
                        .param("revisionId", revisionId)
                        .param("documentId", documentId)
                        .update();
            }
        }
    }

    private Map<UUID, UUID> importOutlines(UUID workspaceId, UUID bookId, List<OutlineSnapshot> outlines,
                                           Map<UUID, UUID> chapterIds) {
        Map<UUID, UUID> ids = new HashMap<>();
        for (OutlineSnapshot outline : outlines) {
            UUID id = UUID.randomUUID();
            ids.put(outline.id(), id);
            jdbcClient.sql("""
                            insert into outline_node
                                (id, workspace_id, book_id, parent_id, type, title, content, status,
                                 pacing_tags, chapter_id, position, version, deleted_at, created_at, updated_at)
                            values (:id, :workspaceId, :bookId, null, :type, :title, :content, :status,
                                    :tags::jsonb, :chapterId, :position, :version, :deletedAt, :createdAt, :updatedAt)
                            """)
                    .param("id", id)
                    .param("workspaceId", workspaceId)
                    .param("bookId", bookId)
                    .param("type", outline.type())
                    .param("title", outline.title())
                    .param("content", outline.content())
                    .param("status", outline.status())
                    .param("tags", jsonMapper.writeValueAsString(outline.pacingTags() == null ? List.of() : outline.pacingTags()))
                    .param("chapterId", outline.chapterId() == null ? null : chapterIds.get(outline.chapterId()))
                    .param("position", outline.position())
                    .param("version", outline.version())
                    .param("deletedAt", JdbcTime.utc(outline.deletedAt()))
                    .param("createdAt", JdbcTime.utc(outline.createdAt()))
                    .param("updatedAt", JdbcTime.utc(outline.updatedAt()))
                    .update();
        }
        for (OutlineSnapshot outline : outlines) {
            UUID id = ids.get(outline.id());
            UUID parentId = outline.parentId() == null ? null : ids.get(outline.parentId());
            if (id != null && parentId != null) {
                jdbcClient.sql("update outline_node set parent_id = :parentId where id = :id")
                        .param("parentId", parentId)
                        .param("id", id)
                        .update();
            }
        }
        return ids;
    }

    private void importRecycle(UUID workspaceId, UUID bookId, List<RecycleSnapshot> recycle,
                               Map<UUID, UUID> chapterIds, Map<UUID, UUID> outlineIds) {
        for (RecycleSnapshot entry : recycle) {
            UUID entityId = "chapter".equals(entry.entityType())
                    ? chapterIds.get(entry.entityId()) : outlineIds.get(entry.entityId());
            if (entityId == null) {
                continue;
            }
            jdbcClient.sql("""
                            insert into recycle_entry
                                (workspace_id, book_id, entity_type, entity_id, title, deleted_at, purge_at,
                                 restorable, restored_at, snapshot)
                            values (:workspaceId, :bookId, :entityType, :entityId, :title, :deletedAt, :purgeAt,
                                    :restorable, :restoredAt, :snapshot::jsonb)
                            """)
                    .param("workspaceId", workspaceId)
                    .param("bookId", bookId)
                    .param("entityType", entry.entityType())
                    .param("entityId", entityId)
                    .param("title", entry.title())
                    .param("deletedAt", JdbcTime.utc(entry.deletedAt()))
                    .param("purgeAt", JdbcTime.utc(entry.purgeAt()))
                    .param("restorable", entry.restorable())
                    .param("restoredAt", JdbcTime.utc(entry.restoredAt()))
                    .param("snapshot", json(entry.snapshot()))
                    .update();
        }
    }

    private String json(JsonNode node) {
        return node == null ? "{}" : jsonMapper.writeValueAsString(node);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        java.sql.Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static List<String> stringArray(ResultSet rs, String column) throws SQLException {
        java.sql.Array array = rs.getArray(column);
        if (array == null) {
            return List.of();
        }
        String[] values = (String[]) array.getArray();
        return values.length == 0 ? List.of() : List.of(values);
    }

    private record BookRow(UUID id, String title, String description, String status, long version,
                           long timelineRevision, int dataSchemaVersion, Instant createdAt, Instant updatedAt) {
    }
}
