package com.zhixuan.studio.api.workbench.model;

import java.time.Instant;
import java.util.UUID;

public record WorkbenchProjectSummary(
        UUID id,
        UUID workspaceId,
        String title,
        String authorName,
        String status,
        long revision,
        int schemaVersion,
        Instant createdAt,
        Instant updatedAt
) {
}
