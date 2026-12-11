package com.zhixuan.studio.api.auth.model;

import java.util.UUID;

public record CurrentUser(UUID userId, String displayName, UUID workspaceId, UUID deviceId) {
}
