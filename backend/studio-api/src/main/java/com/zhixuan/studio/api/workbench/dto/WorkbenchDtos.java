package com.zhixuan.studio.api.workbench.dto;

import com.zhixuan.studio.api.workbench.model.WorkbenchProjectSummary;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class WorkbenchDtos {

    private WorkbenchDtos() {
    }

    public record ProjectListResponse(List<WorkbenchProjectSummary> items) {
    }

    public record CreateProjectRequest(
            @NotBlank @Size(max = 200) String title,
            @Size(max = 128) String authorName,
            String template
    ) {
    }

    public record UpdateProjectRequest(
            @Positive long baseRevision,
            @Size(min = 1, max = 200) String title,
            @Size(max = 128) String authorName,
            String status
    ) {
        public boolean hasChanges() {
            return title != null || authorName != null || status != null;
        }
    }

    public record SaveWorkbenchDocumentRequest(
            @Positive long baseRevision,
            @NotNull JsonNode document
    ) {
    }

    public record WorkbenchDocumentResponse(
            UUID projectId,
            long revision,
            int schemaVersion,
            JsonNode document,
            Instant updatedAt
    ) {
    }

    public record SaveWorkbenchDocumentResponse(
            UUID projectId,
            long revision,
            Instant updatedAt
    ) {
    }

    public record ConsistencyCheckRequest(JsonNode document) {
    }

    public record ConsistencyIssue(
            String rule,
            String severity,
            String message,
            String entityType,
            String entityId,
            String chapterId,
            String path
    ) {
    }

    public record ConsistencyCheckResponse(
            Instant checkedAt,
            long revision,
            List<ConsistencyIssue> issues,
            int errorCount,
            int warningCount
    ) {
    }
}
