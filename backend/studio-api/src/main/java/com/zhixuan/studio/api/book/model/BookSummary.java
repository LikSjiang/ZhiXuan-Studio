package com.zhixuan.studio.api.book.model;

import java.time.Instant;
import java.util.UUID;

public record BookSummary(
        UUID id,
        UUID workspaceId,
        String title,
        String description,
        UUID coverAttachmentId,
        String status,
        long version,
        long timelineRevision,
        int chapterCount,
        int wordCount,
        Instant updatedAt
) {
}
