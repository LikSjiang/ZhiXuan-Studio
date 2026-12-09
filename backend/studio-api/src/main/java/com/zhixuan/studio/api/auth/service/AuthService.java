package com.zhixuan.studio.api.auth.service;

import com.zhixuan.studio.api.auth.model.AuthenticatedUser;
import com.zhixuan.studio.api.auth.model.Session;
import com.zhixuan.studio.api.auth.model.SessionIssued;

import java.util.List;
import java.util.UUID;

public interface AuthService {

    SessionIssued login(String requestedUsername, String password, String deviceName, String userAgent, String remoteKey);

    AuthenticatedUser authenticate(String sessionId);

    void verifyCsrf(AuthenticatedUser user, String headerToken, String cookieToken);

    List<Session> listSessions(AuthenticatedUser user);

    void revokeDevice(AuthenticatedUser user, UUID deviceId);

    void logout(String sessionId);
}
