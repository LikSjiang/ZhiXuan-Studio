package com.zhixuan.studio.core.sync;

import com.zhixuan.studio.api.chapter.dto.ChapterDtos.ChapterDeletePreviewRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.ConfirmChapterDeleteRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.CreateChapterRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.SaveChapterTextRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.UpdateChapterRequest;
import com.zhixuan.studio.api.chapter.model.ChapterModels.CanonicalDocument;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Chapter;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Preview;
import com.zhixuan.studio.api.chapter.model.ChapterModels.SaveResult;
import com.zhixuan.studio.api.chapter.service.ChapterService;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.CreateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.dto.OutlineDtos.UpdateOutlineNodeRequest;
import com.zhixuan.studio.api.outline.model.OutlineNode;
import com.zhixuan.studio.api.outline.service.OutlineService;
import com.zhixuan.studio.api.sync.dto.SyncDtos.PushRequest;
import com.zhixuan.studio.api.sync.model.SyncModels.Applied;
import com.zhixuan.studio.api.sync.model.SyncModels.Conflicted;
import com.zhixuan.studio.api.sync.model.SyncModels.OfflineItem;
import com.zhixuan.studio.api.sync.model.SyncModels.OfflineManifest;
import com.zhixuan.studio.api.sync.model.SyncModels.OfflineOmission;
import com.zhixuan.studio.api.sync.model.SyncModels.PullResponse;
import com.zhixuan.studio.api.sync.model.SyncModels.PushReceipt;
import com.zhixuan.studio.api.sync.model.SyncModels.Rejected;
import com.zhixuan.studio.api.sync.model.SyncModels.Retryable;
import com.zhixuan.studio.api.sync.model.SyncModels.SyncChange;
import com.zhixuan.studio.api.sync.model.SyncModels.SyncOperation;
import com.zhixuan.studio.api.sync.service.SyncService;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.core.chapter.CanonicalDocuments;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class SyncServiceImpl implements SyncService {

    private final JdbcClient jdbcClient;
    private final JsonMapper jsonMapper;
    private final CanonicalDocuments documents;
    private final ChapterService chapterService;
    private final OutlineService outlineService;
    private final TransactionTemplate operationTransaction;
    private final TransactionTemplate receiptTransaction;

    public SyncServiceImpl(JdbcClient jdbcClient, JsonMapper jsonMapper, CanonicalDocuments documents,
                           ChapterService chapterService,
                           OutlineService outlineService, PlatformTransactionManager transactionManager) {
        this.jdbcClient = jdbcClient;
        this.jsonMapper = jsonMapper;
        this.documents = documents;
        this.chapterService = chapterService;
        this.outlineService = outlineService;
        this.operationTransaction = new TransactionTemplate(transactionManager);
        this.receiptTransaction = new TransactionTemplate(transactionManager);
        this.receiptTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public PullResponse pull(UUID workspaceId, UUID deviceId, UUID bookId, String cursor, int limit) {
        requireBook(workspaceId, bookId);
        long after = parseCursor(cursor);
        List<ChangeRow> rows = jdbcClient.sql("""
                        select seq, object_type, object_id, change_type, version, payload::text as payload, created_at
                        from sync_change
                        where workspace_id = :workspaceId and book_id = :bookId and seq > :cursor
                        order by seq
                        limit :limit
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("cursor", after)
                .param("limit", Math.max(1, Math.min(limit, 1000)) + 1)
                .query((rs, rowNum) -> new ChangeRow(
                        rs.getLong("seq"),
                        rs.getString("object_type"),
                        rs.getObject("object_id", UUID.class),
                        rs.getString("change_type"),
                        rs.getLong("version"),
                        rs.getString("payload"),
                        rs.getTimestamp("created_at").toInstant()))
                .list();
        boolean hasMore = rows.size() > limit;
        List<ChangeRow> page = hasMore ? rows.subList(0, limit) : rows;
        long nextCursor = page.isEmpty() ? maxSequence(workspaceId, bookId) : page.getLast().seq();
        List<SyncChange> changes = page.stream()
                .map(this::toChange)
                .toList();
        saveCursor(workspaceId, deviceId, bookId, nextCursor);
        return new PullResponse(changes, Long.toString(nextCursor), hasMore);
    }

    @Override
    public synchronized PushReceipt push(UUID workspaceId, UUID deviceId, UUID bookId, PushRequest request) {
        requireBook(workspaceId, bookId);
        List<SyncOperation> operations = new ArrayList<>(request.operations());
        operations.sort(Comparator.comparing(SyncOperation::localSequence,
                Comparator.nullsLast(Integer::compareTo)));
        List<Applied> applied = new ArrayList<>();
        List<Conflicted> conflicted = new ArrayList<>();
        List<Retryable> retryable = new ArrayList<>();
        List<Rejected> rejected = new ArrayList<>();
        for (SyncOperation operation : operations) {
            ExistingReceipt existing = findReceipt(workspaceId, operation.mutationId());
            if (existing != null) {
                replay(existing, applied, conflicted, retryable, rejected);
                continue;
            }
            try {
                Applied result = operationTransaction.execute(status -> {
                    Applied appliedResult = apply(workspaceId, bookId, operation);
                    resolveOpenConflicts(workspaceId, bookId, operation);
                    return appliedResult;
                });
                if (result == null) {
                    throw new IllegalStateException("Operation did not return a result");
                }
                applied.add(result);
                saveReceipt(workspaceId, bookId, operation, "APPLIED", result.version(), null, null);
            } catch (ApiException ex) {
                if (ex.status() == HttpStatus.CONFLICT && ex.code() == ErrorCode.VERSION_CONFLICT) {
                    UUID conflictId = recordConflict(workspaceId, bookId, operation);
                    Long serverVersion = objectVersion(workspaceId, bookId, operation.objectType(), operation.objectId());
                    conflicted.add(new Conflicted(operation.mutationId(), operation.objectId(), "text",
                            serverVersion, conflictId));
                    saveReceipt(workspaceId, bookId, operation, "CONFLICT", null, conflictId, ex.getMessage());
                } else {
                    rejected.add(new Rejected(operation.mutationId(), ex.code().name(), ex.getMessage()));
                    saveReceipt(workspaceId, bookId, operation, "REJECTED", null, null, ex.getMessage());
                }
            } catch (TransientDataAccessException | DataAccessResourceFailureException ex) {
                retryable.add(new Retryable(operation.mutationId(), "Temporary storage failure"));
                saveReceipt(workspaceId, bookId, operation, "RETRYABLE", null, null, ex.getMessage());
            } catch (IllegalArgumentException ex) {
                rejected.add(new Rejected(operation.mutationId(), ErrorCode.VALIDATION_ERROR.name(), ex.getMessage()));
                saveReceipt(workspaceId, bookId, operation, "REJECTED", null, null, ex.getMessage());
            } catch (RuntimeException ex) {
                retryable.add(new Retryable(operation.mutationId(), "Operation failed and may be retried"));
                saveReceipt(workspaceId, bookId, operation, "RETRYABLE", null, null, ex.getMessage());
            }
        }
        long cursor = maxSequence(workspaceId, bookId);
        saveCursor(workspaceId, deviceId, bookId, cursor);
        return new PushReceipt(applied, conflicted, retryable, rejected, Long.toString(cursor));
    }

    @Override
    public OfflineManifest manifest(UUID workspaceId, UUID bookId) {
        long timelineRevision = jdbcClient.sql("""
                        select timeline_revision from book where id = :bookId and workspace_id = :workspaceId
                        """)
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query(Long.class)
                .optional()
                .orElseThrow(ApiException::notFound);
        List<OfflineItem> items = new ArrayList<>();
        long[] total = {0};
        jdbcClient.sql("""
                        select c.id as chapter_id, c.version as chapter_version, c.title, c.position,
                               c.word_count, c.updated_at,
                               d.id as document_id, d.version as document_version, d.canonical_doc::text as canonical_doc
                        from chapter c
                        join book b on b.id = c.book_id and b.workspace_id = :workspaceId
                        join document d on d.chapter_id = c.id
                        where c.book_id = :bookId and c.deleted_at is null
                        order by c.position, c.id
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .query((rs, rowNum) -> {
                    Map<String, Object> chapterPayload = new LinkedHashMap<>();
                    chapterPayload.put("id", rs.getObject("chapter_id", UUID.class).toString());
                    chapterPayload.put("bookId", bookId.toString());
                    chapterPayload.put("title", rs.getString("title"));
                    chapterPayload.put("position", rs.getInt("position"));
                    chapterPayload.put("version", rs.getLong("chapter_version"));
                    chapterPayload.put("wordCount", rs.getInt("word_count"));
                    chapterPayload.put("updatedAt", rs.getTimestamp("updated_at").toInstant().toString());
                    String chapterJson = jsonMapper.writeValueAsString(chapterPayload);
                    CanonicalDocument canonicalDoc = documents.parse(rs.getString("canonical_doc"));
                    String documentJson = documents.json(canonicalDoc);
                    String chapterPath = "/api/v1/books/" + bookId + "/chapters/"
                            + rs.getObject("chapter_id", UUID.class);
                    OfflineItem chapterItem = new OfflineItem("chapter", rs.getObject("chapter_id", UUID.class),
                            rs.getLong("chapter_version"), chapterJson.getBytes(StandardCharsets.UTF_8).length,
                            sha256(chapterJson), chapterPath);
                    OfflineItem documentItem = new OfflineItem("document", rs.getObject("document_id", UUID.class),
                            rs.getLong("document_version"), documentJson.getBytes(StandardCharsets.UTF_8).length,
                            sha256(documentJson), chapterPath);
                    items.add(chapterItem);
                    items.add(documentItem);
                    total[0] += chapterItem.sizeBytes() + documentItem.sizeBytes();
                    return null;
                })
                .list();
        List<OutlineNode> outlines = outlineRows(workspaceId, bookId);
        for (OutlineNode node : outlines) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("id", node.id());
            payload.put("bookId", node.bookId());
            payload.put("parentId", node.parentId());
            payload.put("type", node.type());
            payload.put("title", node.title());
            payload.put("content", node.content());
            payload.put("status", node.status());
            payload.put("pacingTags", node.pacingTags());
            payload.put("chapterId", node.chapterId());
            payload.put("version", node.version());
            String json = jsonMapper.writeValueAsString(payload);
            OfflineItem item = new OfflineItem("outline", node.id(), node.version(),
                    json.getBytes(StandardCharsets.UTF_8).length, sha256(json),
                    "/api/v1/books/" + bookId + "/outline/nodes");
            items.add(item);
            total[0] += item.sizeBytes();
        }
        List<OfflineOmission> omissions = List.of(
                new OfflineOmission("entity", "阶段 A 暂不提供设定实体离线"),
                new OfflineOmission("event", "阶段 A 暂不提供时间线事件离线"),
                new OfflineOmission("holding", "阶段 A 暂不提供库存快照离线"),
                new OfflineOmission("rule", "阶段 A 暂不提供规则离线"),
                new OfflineOmission("foreshadow", "阶段 A 暂不提供伏笔离线"),
                new OfflineOmission("attachment", "阶段 A 暂不提供附件与封面离线"));
        String manifestVersion = sha256(items.stream()
                .map(item -> item.kind() + ":" + item.objectId() + ":" + item.version() + ":" + item.checksum())
                .sorted()
                .reduce("", String::concat));
        return new OfflineManifest(bookId, manifestVersion, timelineRevision, Instant.now(), total[0], items, omissions);
    }

    private List<OutlineNode> outlineRows(UUID workspaceId, UUID bookId) {
        return jdbcClient.sql("""
                        select n.id, n.book_id, n.parent_id, n.type, n.title, n.content, n.status,
                               array(select jsonb_array_elements_text(n.pacing_tags)) as pacing_tags,
                               n.chapter_id, n.version
                        from outline_node n
                        join book b on b.id = n.book_id and b.workspace_id = :workspaceId
                        where n.book_id = :bookId and n.deleted_at is null
                        order by n.position, n.id
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .query((rs, rowNum) -> new OutlineNode(
                        rs.getObject("id", UUID.class),
                        rs.getObject("book_id", UUID.class),
                        rs.getObject("parent_id", UUID.class),
                        rs.getString("type"),
                        rs.getString("title"),
                        rs.getString("content"),
                        rs.getString("status"),
                        stringArray(rs, "pacing_tags"),
                        rs.getObject("chapter_id", UUID.class),
                        rs.getLong("version"),
                        List.of()))
                .list();
    }

    private Applied apply(UUID workspaceId, UUID bookId, SyncOperation operation) {
        requireOperation(operation);
        return switch (operation.objectType()) {
            case "chapter" -> applyChapter(workspaceId, bookId, operation);
            case "document" -> applyDocument(workspaceId, bookId, operation);
            case "outlineNode" -> applyOutline(workspaceId, bookId, operation);
            default -> throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.VALIDATION_ERROR,
                    "Unsupported offline object type: " + operation.objectType());
        };
    }

    private Applied applyChapter(UUID workspaceId, UUID bookId, SyncOperation operation) {
        return switch (operation.operation()) {
            case "create" -> {
                CreateChapterRequest request = convert(operation.payload(), CreateChapterRequest.class);
                Chapter chapter = chapterService.create(workspaceId, bookId, request);
                yield new Applied(operation.mutationId(), chapter.id(), chapter.version());
            }
            case "update" -> {
                UpdateChapterRequest request = convert(operation.payload(), UpdateChapterRequest.class);
                Chapter chapter = chapterService.rename(workspaceId, bookId, operation.objectId(), request);
                yield new Applied(operation.mutationId(), chapter.id(), chapter.version());
            }
            case "delete" -> {
                long timeline = jdbcClient.sql("""
                                select timeline_revision from book where id = :bookId and workspace_id = :workspaceId
                                """)
                        .param("bookId", bookId)
                        .param("workspaceId", workspaceId)
                        .query(Long.class)
                        .single();
                Preview preview = chapterService.createDeletePreview(workspaceId, bookId,
                        new ChapterDeletePreviewRequest(operation.objectId(), timeline));
                chapterService.confirmDelete(workspaceId, bookId, preview.previewId(),
                        new ConfirmChapterDeleteRequest(true, preview.fingerprint()));
                long version = operation.baseVersion() == null ? 1 : operation.baseVersion() + 1;
                yield new Applied(operation.mutationId(), operation.objectId(), version);
            }
            default -> throw validation("Unsupported chapter operation");
        };
    }

    private Applied applyDocument(UUID workspaceId, UUID bookId, SyncOperation operation) {
        if (!"update".equals(operation.operation())) {
            throw validation("Only document updates are supported in offline push");
        }
        SaveChapterTextRequest request = convert(operation.payload(), SaveChapterTextRequest.class);
        UUID chapterId = payloadUuid(operation.payload(), "chapterId");
        if (chapterId == null) {
            chapterId = jdbcClient.sql("""
                            select c.id from document d
                            join chapter c on c.id = d.chapter_id and c.book_id = d.book_id
                            join book b on b.id = d.book_id and b.workspace_id = :workspaceId
                            where d.id = :documentId and d.book_id = :bookId
                            """)
                    .param("workspaceId", workspaceId)
                    .param("bookId", bookId)
                    .param("documentId", operation.objectId())
                    .query(UUID.class)
                    .optional()
                    .orElseThrow(ApiException::notFound);
        }
        long baseVersion = request.baseVersion() != 0 ? request.baseVersion()
                : operation.baseVersion() == null ? 0 : operation.baseVersion();
        SaveChapterTextRequest effective = new SaveChapterTextRequest(baseVersion, request.canonicalDoc(),
                request.saveReason() == null ? "autosave" : request.saveReason(), request.clientSavedAt());
        SaveResult saved = chapterService.saveText(workspaceId, bookId, chapterId, effective);
        return new Applied(operation.mutationId(), operation.objectId(), saved.version());
    }

    private Applied applyOutline(UUID workspaceId, UUID bookId, SyncOperation operation) {
        return switch (operation.operation()) {
            case "create" -> {
                CreateOutlineNodeRequest request = convert(operation.payload(), CreateOutlineNodeRequest.class);
                OutlineNode node = outlineService.create(workspaceId, bookId, request);
                yield new Applied(operation.mutationId(), node.id(), node.version());
            }
            case "update" -> {
                UpdateOutlineNodeRequest request = convert(operation.payload(), UpdateOutlineNodeRequest.class);
                OutlineNode node = outlineService.update(workspaceId, bookId, operation.objectId(), request);
                yield new Applied(operation.mutationId(), node.id(), node.version());
            }
            case "delete" -> {
                if (operation.baseVersion() == null) {
                    throw validation("baseVersion is required for outline deletion");
                }
                outlineService.delete(workspaceId, bookId, operation.objectId(), operation.baseVersion());
                yield new Applied(operation.mutationId(), operation.objectId(), operation.baseVersion() + 1);
            }
            default -> throw validation("Unsupported outline operation");
        };
    }

    private void replay(ExistingReceipt receipt, List<Applied> applied, List<Conflicted> conflicted,
                        List<Retryable> retryable, List<Rejected> rejected) {
        switch (receipt.status()) {
            case "APPLIED" -> applied.add(new Applied(receipt.mutationId(), receipt.objectId(),
                    receipt.appliedVersion() == null ? 0 : receipt.appliedVersion()));
            case "CONFLICT" -> conflicted.add(new Conflicted(receipt.mutationId(), receipt.objectId(), "text",
                    receipt.serverVersion(), receipt.conflictId()));
            case "RETRYABLE" -> retryable.add(new Retryable(receipt.mutationId(), receipt.message()));
            default -> rejected.add(new Rejected(receipt.mutationId(),
                    receipt.code() == null ? ErrorCode.VALIDATION_ERROR.name() : receipt.code(),
                    receipt.message() == null ? "Operation was rejected" : receipt.message()));
        }
    }

    private UUID recordConflict(UUID workspaceId, UUID bookId, SyncOperation operation) {
        UUID id = UUID.randomUUID();
        String localPayload = operation.payload() == null ? null : jsonMapper.writeValueAsString(operation.payload());
        Long serverVersion = objectVersion(workspaceId, bookId, operation.objectType(), operation.objectId());
        receiptTransaction.executeWithoutResult(status -> jdbcClient.sql("""
                        insert into sync_conflict
                            (id, workspace_id, book_id, object_type, object_id, mutation_id, base_version,
                             server_version, local_payload, conflict_kind, status)
                        values (:id, :workspaceId, :bookId, :objectType, :objectId, :mutationId, :baseVersion,
                                :serverVersion, :localPayload::jsonb, 'text', 'open')
                        """)
                .param("id", id)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("objectType", operation.objectType())
                .param("objectId", operation.objectId())
                .param("mutationId", operation.mutationId())
                .param("baseVersion", operation.baseVersion())
                .param("serverVersion", serverVersion)
                .param("localPayload", localPayload, java.sql.Types.VARCHAR)
                .update());
        return id;
    }

    private void resolveOpenConflicts(UUID workspaceId, UUID bookId, SyncOperation operation) {
        jdbcClient.sql("""
                        update sync_conflict
                        set status = 'resolved', resolved_at = now()
                        where workspace_id = :workspaceId and book_id = :bookId
                          and object_type = :objectType and object_id = :objectId and status = 'open'
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("objectType", operation.objectType())
                .param("objectId", operation.objectId())
                .update();
    }

    private void saveReceipt(UUID workspaceId, UUID bookId, SyncOperation operation, String status,
                             Long appliedVersion, UUID conflictId, String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", status);
        if (conflictId != null) {
            result.put("conflictId", conflictId);
        }
        if (message != null) {
            result.put("message", message);
        }
        receiptTransaction.executeWithoutResult(tx -> jdbcClient.sql("""
                        insert into sync_operation_receipt
                            (workspace_id, book_id, mutation_id, object_type, object_id, operation,
                             base_version, applied_version, status, result)
                        values (:workspaceId, :bookId, :mutationId, :objectType, :objectId, :operation,
                                :baseVersion, :appliedVersion, :status, :result::jsonb)
                        on conflict (workspace_id, mutation_id) do nothing
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .param("mutationId", operation.mutationId())
                .param("objectType", operation.objectType())
                .param("objectId", operation.objectId())
                .param("operation", operation.operation())
                .param("baseVersion", operation.baseVersion())
                .param("appliedVersion", appliedVersion)
                .param("status", status)
                .param("result", jsonMapper.writeValueAsString(result))
                .update());
    }

    private ExistingReceipt findReceipt(UUID workspaceId, UUID mutationId) {
        if (mutationId == null) {
            throw validation("mutationId is required");
        }
        return jdbcClient.sql("""
                        select r.mutation_id, r.object_id, r.status, r.applied_version,
                               c.id as conflict_id, c.server_version, c.conflict_kind,
                               r.result->>'message' as message, r.result->>'code' as code
                        from sync_operation_receipt r
                        left join lateral (
                            select id, server_version, conflict_kind from sync_conflict
                            where workspace_id = r.workspace_id and mutation_id = r.mutation_id
                            order by created_at desc limit 1
                        ) c on true
                        where r.workspace_id = :workspaceId and r.mutation_id = :mutationId
                        """)
                .param("workspaceId", workspaceId)
                .param("mutationId", mutationId)
                .query((rs, rowNum) -> new ExistingReceipt(
                        rs.getObject("mutation_id", UUID.class),
                        rs.getObject("object_id", UUID.class),
                        rs.getString("status"),
                        rs.getObject("applied_version", Long.class),
                        rs.getObject("conflict_id", UUID.class),
                        rs.getObject("server_version", Long.class),
                        rs.getString("message"),
                        rs.getString("code")))
                .optional()
                .orElse(null);
    }

    private Long objectVersion(UUID workspaceId, UUID bookId, String objectType, UUID objectId) {
        String sql = switch (objectType) {
            case "chapter" -> "select version from chapter where id = :id and book_id = :bookId";
            case "document" -> "select version from document where id = :id and book_id = :bookId";
            case "outlineNode" -> "select version from outline_node where id = :id and book_id = :bookId";
            default -> null;
        };
        if (sql == null) {
            return null;
        }
        return jdbcClient.sql(sql)
                .param("id", objectId)
                .param("bookId", bookId)
                .query(Long.class)
                .optional()
                .orElse(null);
    }

    private long maxSequence(UUID workspaceId, UUID bookId) {
        return jdbcClient.sql("""
                        select coalesce(max(seq), 0) from sync_change
                        where workspace_id = :workspaceId and book_id = :bookId
                        """)
                .param("workspaceId", workspaceId)
                .param("bookId", bookId)
                .query(Long.class)
                .single();
    }

    private void saveCursor(UUID workspaceId, UUID deviceId, UUID bookId, long cursor) {
        jdbcClient.sql("""
                        insert into sync_cursor (workspace_id, device_id, book_id, cursor)
                        values (:workspaceId, :deviceId, :bookId, :cursor)
                        on conflict (workspace_id, device_id, book_id) do update
                        set cursor = greatest(sync_cursor.cursor, excluded.cursor), updated_at = now()
                        """)
                .param("workspaceId", workspaceId)
                .param("deviceId", deviceId)
                .param("bookId", bookId)
                .param("cursor", cursor)
                .update();
    }

    private void requireBook(UUID workspaceId, UUID bookId) {
        boolean exists = jdbcClient.sql("select exists(select 1 from book where id = :bookId and workspace_id = :workspaceId)")
                .param("bookId", bookId)
                .param("workspaceId", workspaceId)
                .query(Boolean.class)
                .single();
        if (!exists) {
            throw ApiException.notFound();
        }
    }

    private void requireOperation(SyncOperation operation) {
        if (operation.mutationId() == null || operation.objectType() == null || operation.objectId() == null
                || operation.operation() == null) {
            throw validation("mutationId, objectType, objectId and operation are required");
        }
    }

    private SyncChange toChange(ChangeRow row) {
        Object payload = row.payload() == null ? null : jsonMapper.readValue(row.payload(), Object.class);
        return new SyncChange(row.objectType(), row.objectId(), row.changeType(), row.version(), payload,
                row.createdAt());
    }

    private UUID payloadUuid(Object payload, String field) {
        if (payload == null) {
            return null;
        }
        JsonNode node = jsonMapper.valueToTree(payload);
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : UUID.fromString(value.asText());
    }

    private <T> T convert(Object payload, Class<T> type) {
        if (payload == null) {
            throw validation("Operation payload is required");
        }
        try {
            return jsonMapper.convertValue(payload, type);
        } catch (IllegalArgumentException ex) {
            throw validation("Operation payload is invalid: " + ex.getMessage());
        }
    }

    private static long parseCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return 0;
        }
        try {
            long value = Long.parseLong(cursor);
            if (value < 0) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException ex) {
            throw validation("Invalid sync cursor");
        }
    }

    private static List<String> stringArray(ResultSet rs, String column) throws SQLException {
        java.sql.Array array = rs.getArray(column);
        if (array == null) {
            return List.of();
        }
        String[] values = (String[]) array.getArray();
        return List.of(values);
    }

    private static ApiException validation(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, message);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private record ChangeRow(long seq, String objectType, UUID objectId, String changeType, long version,
                             String payload, Instant createdAt) {
    }

    private record ExistingReceipt(UUID mutationId, UUID objectId, String status, Long appliedVersion,
                                   UUID conflictId, Long serverVersion, String message, String code) {
    }
}
