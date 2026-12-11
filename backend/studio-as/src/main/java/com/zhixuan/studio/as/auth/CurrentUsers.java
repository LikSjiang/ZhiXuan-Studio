package com.zhixuan.studio.as.auth;

import com.zhixuan.studio.api.auth.model.CurrentUser;
import com.zhixuan.studio.api.auth.model.AuthenticatedUser;
import com.zhixuan.studio.common.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;

public final class CurrentUsers {

    private CurrentUsers() {
    }

    public static CurrentUser require(HttpServletRequest request) {
        Object value = request.getAttribute(AuthFilter.CURRENT_PRINCIPAL);
        if (value instanceof CurrentUser user) {
            return user;
        }
        throw ApiException.unauthenticated();
    }

    public static AuthenticatedUser requireAuthenticated(HttpServletRequest request) {
        Object value = request.getAttribute(AuthFilter.CURRENT_USER);
        if (value instanceof AuthenticatedUser user) {
            return user;
        }
        throw ApiException.unauthenticated();
    }
}
