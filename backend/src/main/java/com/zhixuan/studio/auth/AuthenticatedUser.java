package com.zhixuan.studio.auth;

import java.util.UUID;

public record AuthenticatedUser(UUID userId, String displayName, UUID workspaceId, Session session) {
}
