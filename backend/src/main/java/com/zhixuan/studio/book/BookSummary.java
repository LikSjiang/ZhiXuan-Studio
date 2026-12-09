package com.zhixuan.studio.book;

import java.time.Instant;
import java.util.UUID;

public record BookSummary(
        UUID id,
        UUID workspaceId,
        String title,
        String status,
        long version,
        long timelineRevision,
        int chapterCount,
        int wordCount,
        Instant updatedAt
) {
}
