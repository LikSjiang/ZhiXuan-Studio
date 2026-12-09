package com.zhixuan.studio.api.auth.model;

import java.util.UUID;

public record AuthenticatedUser(UUID userId, String displayName, UUID workspaceId, Session session) {
}
