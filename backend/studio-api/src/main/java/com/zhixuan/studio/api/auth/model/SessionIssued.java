package com.zhixuan.studio.api.auth.model;

import java.util.UUID;

public record SessionIssued(
        Session session,
        String sessionToken,
        String csrfToken,
        UUID userId,
        String displayName,
        UUID workspaceId
) {
}
