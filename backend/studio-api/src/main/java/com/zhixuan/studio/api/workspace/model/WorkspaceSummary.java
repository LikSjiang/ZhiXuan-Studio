package com.zhixuan.studio.api.workspace.model;

import java.util.UUID;

public record WorkspaceSummary(UUID id, UUID ownerId, String name) {
}
