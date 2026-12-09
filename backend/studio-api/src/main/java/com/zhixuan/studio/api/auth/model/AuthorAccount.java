package com.zhixuan.studio.api.auth.model;

import java.util.UUID;

public record AuthorAccount(UUID id, String displayName, String passwordHash) {
}
