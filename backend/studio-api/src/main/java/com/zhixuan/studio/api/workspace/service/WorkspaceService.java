package com.zhixuan.studio.api.workspace.service;

import com.zhixuan.studio.api.workspace.model.WorkspaceSummary;

import java.util.UUID;

public interface WorkspaceService {

    WorkspaceSummary ensureWorkspace(UUID ownerId);
}
