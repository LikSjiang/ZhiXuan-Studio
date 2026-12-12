package com.zhixuan.studio.api.auth.model;

public record SessionCreated(Session session, String sessionToken, String csrfToken) {
}
