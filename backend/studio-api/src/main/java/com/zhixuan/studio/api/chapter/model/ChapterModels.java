package com.zhixuan.studio.api.chapter.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ChapterModels {

    private ChapterModels() {
    }

    public record CanonicalDocument(String format, int formatVersion, String plainText, List<CanonicalBlock> blocks) {
    }

    public record CanonicalBlock(String type, Integer level, String text, List<String> marks) {
    }

    public record DocumentContent(UUID documentId, long version, CanonicalDocument canonicalDoc) {
    }

    public record ChapterSummary(
            UUID id,
            UUID bookId,
            String title,
            String positionKey,
            long version,
            Long documentVersion,
            int wordCount,
            boolean deleted,
            Instant updatedAt
    ) {
    }

    public record Chapter(
            UUID id,
            UUID bookId,
            String title,
            String positionKey,
            long version,
            Long documentVersion,
            int wordCount,
            boolean deleted,
            Instant updatedAt,
            DocumentContent document,
            List<UUID> outlineLinks
    ) {
    }

    public record ChapterPage(List<ChapterSummary> items, String nextCursor) {
    }

    public record SaveResult(UUID documentId, long version, long timelineRevision, UUID revisionId) {
    }

    public record DocumentRevision(
            UUID id,
            UUID documentId,
            UUID chapterId,
            UUID parentRevisionId,
            Instant createdAt,
            boolean pinned,
            int byteSize,
            String contentHash,
            Instant purgeAfter,
            String saveReason
    ) {
    }

    public record DocumentRevisionDetail(
            UUID id,
            UUID documentId,
            UUID chapterId,
            UUID parentRevisionId,
            Instant createdAt,
            boolean pinned,
            int byteSize,
            String contentHash,
            Instant purgeAfter,
            String saveReason,
            CanonicalDocument canonicalDoc
    ) {
    }

    public record RevisionPage(List<DocumentRevision> items, String nextCursor, int retentionDays) {
    }

    public record RevisionRestoreResult(UUID documentId, long version, UUID newRevisionId, UUID sourceRevisionId) {
    }

    public record PreviewChange(String kind, String objectType, UUID objectId, Object before, Object after) {
    }

    public record PreviewIssue(String severity, String code, String message, UUID chapterId, UUID eventId) {
    }

    public record Preview(
            UUID previewId,
            String status,
            long baseTimelineRevision,
            String fingerprint,
            Instant expiresAt,
            List<PreviewChange> changes,
            List<PreviewIssue> issues
    ) {
    }

    public record RecycleEntry(
            UUID id,
            UUID bookId,
            String entityType,
            UUID entityId,
            String title,
            Instant deletedAt,
            Instant purgeAt,
            boolean restorable
    ) {
    }

    public record RecyclePage(List<RecycleEntry> items, String nextCursor, int retentionDays) {
    }
}
