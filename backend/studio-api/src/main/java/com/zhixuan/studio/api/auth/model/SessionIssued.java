package com.zhixuan.studio.api.auth.model;

import java.util.UUID;

public record SessionIssued(Session session, UUID userId, String displayName, UUID workspaceId) {
}
