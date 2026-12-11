package com.zhixuan.studio.core.backup;

import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record WorkspaceSnapshot(
        int schemaVersion,
        Instant createdAt,
        String workspaceName,
        List<BookSnapshot> books
) {

    public record BookSnapshot(
            UUID id,
            String title,
            String description,
            String status,
            long version,
            long timelineRevision,
            int dataSchemaVersion,
            Instant createdAt,
            Instant updatedAt,
            List<ChapterSnapshot> chapters,
            List<DocumentSnapshot> documents,
            List<RevisionSnapshot> revisions,
            List<OutlineSnapshot> outlines,
            List<RecycleSnapshot> recycle
    ) {
    }

    public record ChapterSnapshot(
            UUID id,
            String title,
            int position,
            int wordCount,
            long version,
            Instant deletedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record DocumentSnapshot(
            UUID id,
            UUID chapterId,
            JsonNode canonicalDoc,
            String plainText,
            long version,
            UUID currentRevisionId,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record RevisionSnapshot(
            UUID id,
            UUID documentId,
            UUID chapterId,
            UUID parentRevisionId,
            JsonNode canonicalDoc,
            String plainText,
            String contentHash,
            int byteSize,
            boolean pinned,
            String saveReason,
            Instant purgeAfter,
            Instant createdAt
    ) {
    }

    public record OutlineSnapshot(
            UUID id,
            UUID parentId,
            String type,
            String title,
            String content,
            String status,
            List<String> pacingTags,
            UUID chapterId,
            int position,
            long version,
            Instant deletedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record RecycleSnapshot(
            String entityType,
            UUID entityId,
            String title,
            Instant deletedAt,
            Instant purgeAt,
            boolean restorable,
            Instant restoredAt,
            JsonNode snapshot
    ) {
    }
}
