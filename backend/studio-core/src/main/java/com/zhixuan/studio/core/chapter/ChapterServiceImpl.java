package com.zhixuan.studio.core.chapter;

import com.zhixuan.studio.api.chapter.dto.ChapterDtos.ChapterDeletePreviewRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.ConfirmChapterDeleteRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.CreateChapterRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.RestoreRecycleRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.RestoreRevisionRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.RevisionPinRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.SaveChapterTextRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.UpdateChapterRequest;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Chapter;
import com.zhixuan.studio.api.chapter.model.ChapterModels.ChapterPage;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentRevision;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentRevisionDetail;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Preview;
import com.zhixuan.studio.api.chapter.model.ChapterModels.RecycleEntry;
import com.zhixuan.studio.api.chapter.model.ChapterModels.RecyclePage;
import com.zhixuan.studio.api.chapter.model.ChapterModels.RevisionPage;
import com.zhixuan.studio.api.chapter.model.ChapterModels.RevisionRestoreResult;
import com.zhixuan.studio.api.chapter.model.ChapterModels.SaveResult;
import com.zhixuan.studio.api.chapter.repository.ChapterRepository;
import com.zhixuan.studio.api.chapter.repository.DocumentRepository;
import com.zhixuan.studio.api.chapter.service.ChapterService;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.core.sync.SyncChangeWriter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ChapterServiceImpl implements ChapterService {

    private static final int RETENTION_DAYS = 30;
    private static final Set<String> SAVE_REASONS = Set.of("autosave", "manual", "switch", "restore");

    private final ChapterRepository chapters;
    private final DocumentRepository documents;
    private final SyncChangeWriter changes;

    public ChapterServiceImpl(ChapterRepository chapters, DocumentRepository documents, SyncChangeWriter changes) {
        this.chapters = chapters;
        this.documents = documents;
        this.changes = changes;
    }

    @Override
    public ChapterPage list(UUID workspaceId, UUID bookId, String cursor, int limit, boolean includeDeleted) {
        Long offset = parseCursor(cursor);
        List<Chapter> items = chapters.list(workspaceId, bookId, offset, limit + 1, includeDeleted).stream()
                .map(summary -> new Chapter(summary.id(), summary.bookId(), summary.title(), summary.positionKey(),
                        summary.version(), summary.documentVersion(), summary.wordCount(), summary.deleted(),
                        summary.updatedAt(), null, List.of()))
                .toList();
        boolean hasMore = items.size() > limit;
        List<Chapter> page = hasMore ? items.subList(0, limit) : items;
        return new ChapterPage(page.stream().map(this::summaryOf).toList(), hasMore ? Long.toString((offset == null ? 0 : offset) + limit) : null);
    }

    @Override
    @Transactional
    public Chapter create(UUID workspaceId, UUID bookId, CreateChapterRequest request) {
        Chapter created = chapters.create(workspaceId, bookId, request.title(), request.afterChapterId(),
                request.baseTimelineRevision());
        changes.append(workspaceId, bookId, "chapter", created.id(), "upsert", created.version(), created);
        return created;
    }

    @Override
    public Chapter get(UUID workspaceId, UUID bookId, UUID chapterId) {
        return chapters.find(workspaceId, bookId, chapterId).orElseThrow(ApiException::notFound);
    }

    @Override
    @Transactional
    public Chapter rename(UUID workspaceId, UUID bookId, UUID chapterId, UpdateChapterRequest request) {
        Chapter renamed = chapters.rename(workspaceId, bookId, chapterId, request.title(), request.baseVersion());
        changes.append(workspaceId, bookId, "chapter", renamed.id(), "upsert", renamed.version(), renamed);
        return renamed;
    }

    @Override
    @Transactional
    public SaveResult saveText(UUID workspaceId, UUID bookId, UUID chapterId, SaveChapterTextRequest request) {
        String reason = request.saveReason();
        if (!SAVE_REASONS.contains(reason)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Unsupported save reason");
        }
        boolean createRevision = shouldSnapshot(workspaceId, bookId, chapterId, reason);
        SaveResult saved = documents.save(workspaceId, bookId, chapterId, request.baseVersion(),
                request.canonicalDoc(), reason, createRevision);
        appendDocumentSaved(workspaceId, bookId, chapterId, saved);
        return saved;
    }

    @Override
    public RevisionPage listRevisions(UUID workspaceId, UUID bookId, UUID chapterId, String cursor, int limit) {
        Long offset = parseCursor(cursor);
        List<DocumentRevision> items = documents.listRevisions(workspaceId, bookId, chapterId, offset, limit + 1);
        boolean hasMore = items.size() > limit;
        List<DocumentRevision> page = hasMore ? items.subList(0, limit) : items;
        return new RevisionPage(page, hasMore ? Long.toString((offset == null ? 0 : offset) + limit) : null, RETENTION_DAYS);
    }

    @Override
    public DocumentRevisionDetail getRevision(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId) {
        return documents.findRevision(workspaceId, bookId, chapterId, revisionId)
                .orElseThrow(ApiException::notFound);
    }

    @Override
    @Transactional
    public DocumentRevision pinRevision(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId,
                                        RevisionPinRequest request) {
        return documents.updatePin(workspaceId, bookId, chapterId, revisionId, request.pinned());
    }

    @Override
    @Transactional
    public RevisionRestoreResult restoreRevision(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId,
                                                 RestoreRevisionRequest request) {
        if (!request.confirmed()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Restore must be confirmed");
        }
        boolean pinned = Boolean.TRUE.equals(request.pinned());
        SaveResult saved = documents.restoreRevision(workspaceId, bookId, chapterId, revisionId,
                request.expectedVersion(), pinned);
        appendDocumentSaved(workspaceId, bookId, chapterId, saved);
        return new RevisionRestoreResult(saved.documentId(), saved.version(), saved.revisionId(), revisionId);
    }

    @Override
    @Transactional
    public Preview createDeletePreview(UUID workspaceId, UUID bookId, ChapterDeletePreviewRequest request) {
        if (request.chapterId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "chapterId is required");
        }
        return chapters.createDeletePreview(workspaceId, bookId, request.chapterId(),
                request.baseTimelineRevision(), Instant.now().plus(10, ChronoUnit.MINUTES));
    }

    @Override
    @Transactional
    public RecycleEntry confirmDelete(UUID workspaceId, UUID bookId, UUID previewId,
                                      ConfirmChapterDeleteRequest request) {
        if (!request.confirmed()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Delete must be confirmed");
        }
        Preview preview = chapters.requireDeletePreview(workspaceId, bookId, previewId);
        if (!"READY".equals(preview.status())) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.PREVIEW_STALE, "Delete preview is stale");
        }
        if (chapters.timelineRevision(workspaceId, bookId) != preview.baseTimelineRevision()) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.PREVIEW_STALE, "Delete preview is stale");
        }
        if (!preview.fingerprint().equals(request.fingerprint())) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.PREVIEW_STALE, "Delete preview fingerprint mismatch");
        }
        UUID chapterId = preview.changes().getFirst().objectId();
        Chapter before = chapters.find(workspaceId, bookId, chapterId).orElseThrow(ApiException::notFound);
        chapters.softDelete(workspaceId, bookId, chapterId);
        chapters.incrementTimelineRevision(workspaceId, bookId);
        RecycleEntry entry = chapters.insertRecycle(workspaceId, bookId, chapterId,
                Instant.now().plus(RETENTION_DAYS, ChronoUnit.DAYS));
        changes.append(workspaceId, bookId, "chapter", chapterId, "delete", before.version() + 1, null);
        return entry;
    }

    @Override
    public RecyclePage listRecycle(UUID workspaceId, UUID bookId, String cursor, int limit, boolean includeExpired) {
        Long offset = parseCursor(cursor);
        List<RecycleEntry> items = chapters.listRecycle(workspaceId, bookId, offset, limit + 1, includeExpired);
        boolean hasMore = items.size() > limit;
        List<RecycleEntry> page = hasMore ? items.subList(0, limit) : items;
        return new RecyclePage(page, hasMore ? Long.toString((offset == null ? 0 : offset) + limit) : null,
                RETENTION_DAYS);
    }

    @Override
    @Transactional
    public Chapter restoreRecycle(UUID workspaceId, UUID bookId, UUID entryId, RestoreRecycleRequest request) {
        if (!request.confirmed()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Restore must be confirmed");
        }
        RecycleEntry entry = chapters.findRecycle(workspaceId, bookId, entryId).orElseThrow(ApiException::notFound);
        if (!entry.restorable()) {
            throw new ApiException(HttpStatus.GONE, ErrorCode.RETENTION_EXPIRED, "Recycle entry is no longer restorable");
        }
        boolean reassign = request.acknowledgedConflicts() != null
                && request.acknowledgedConflicts().contains("position_reassigned");
        chapters.restore(workspaceId, bookId, entry.entityId(), reassign);
        chapters.incrementTimelineRevision(workspaceId, bookId);
        chapters.markRecycleRestored(workspaceId, bookId, entryId);
        Chapter restored = get(workspaceId, bookId, entry.entityId());
        changes.append(workspaceId, bookId, "chapter", restored.id(), "upsert", restored.version(), restored);
        return restored;
    }

    private void appendDocumentSaved(UUID workspaceId, UUID bookId, UUID chapterId, SaveResult saved) {
        documents.findByChapter(workspaceId, bookId, chapterId).ifPresent(document -> {
            changes.append(workspaceId, bookId, "document", document.documentId(), "upsert",
                    document.version(), document);
            chapters.find(workspaceId, bookId, chapterId).ifPresent(chapter ->
                    changes.append(workspaceId, bookId, "chapter", chapter.id(), "upsert", chapter.version(), chapter));
        });
    }

    private boolean shouldSnapshot(UUID workspaceId, UUID bookId, UUID chapterId, String reason) {
        Instant latestCreatedAt = documents.latestRevision(workspaceId, bookId, chapterId)
                .map(com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentRevision::createdAt)
                .orElse(null);
        return RevisionPolicy.shouldSnapshot(reason, latestCreatedAt, Instant.now());
    }

    private static Long parseCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            long value = Long.parseLong(cursor);
            if (value < 0) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Invalid cursor");
        }
    }

    private com.zhixuan.studio.api.chapter.model.ChapterModels.ChapterSummary summaryOf(Chapter chapter) {
        return new com.zhixuan.studio.api.chapter.model.ChapterModels.ChapterSummary(chapter.id(), chapter.bookId(),
                chapter.title(), chapter.positionKey(), chapter.version(), chapter.documentVersion(),
                chapter.wordCount(), chapter.deleted(), chapter.updatedAt());
    }
}
