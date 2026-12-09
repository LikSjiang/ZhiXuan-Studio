package com.zhixuan.studio.core.workspace;

import com.zhixuan.studio.api.workspace.model.WorkspaceSummary;
import com.zhixuan.studio.api.workspace.repository.WorkspaceRepository;
import com.zhixuan.studio.api.workspace.service.WorkspaceService;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class WorkspaceServiceImpl implements WorkspaceService {

    private final WorkspaceRepository workspaces;

    public WorkspaceServiceImpl(WorkspaceRepository workspaces) {
        this.workspaces = workspaces;
    }

    @Override
    public WorkspaceSummary ensureWorkspace(UUID ownerId) {
        return workspaces.findActiveByOwner(ownerId)
                .orElseGet(() -> workspaces.create(ownerId, "我的工作区"));
    }
}
