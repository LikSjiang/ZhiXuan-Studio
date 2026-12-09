package com.zhixuan.studio.api.error;

import jakarta.servlet.http.HttpServletRequest;

import java.util.UUID;

public final class RequestIds {

    public static final String ATTRIBUTE = RequestIds.class.getName() + ".requestId";
    public static final String HEADER = "X-Request-Id";

    private RequestIds() {
    }

    public static String resolve(HttpServletRequest request) {
        String incoming = request.getHeader(HEADER);
        if (incoming != null && !incoming.isBlank() && incoming.length() <= 128) {
            return incoming;
        }
        return UUID.randomUUID().toString();
    }

    public static String of(HttpServletRequest request) {
        Object existing = request.getAttribute(ATTRIBUTE);
        return existing instanceof String value ? value : resolve(request);
    }
}
