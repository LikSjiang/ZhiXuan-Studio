package com.zhixuan.studio.api.workbench.model;

import tools.jackson.databind.JsonNode;

import java.time.Instant;

public record WorkbenchDocumentState(
        JsonNode document,
        long revision,
        int schemaVersion,
        Instant updatedAt
) {
}
