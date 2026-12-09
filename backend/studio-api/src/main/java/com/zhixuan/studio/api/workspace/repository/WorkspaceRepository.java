package com.zhixuan.studio.api.workspace.repository;

import com.zhixuan.studio.api.workspace.model.WorkspaceSummary;

import java.util.Optional;
import java.util.UUID;

public interface WorkspaceRepository {

    Optional<WorkspaceSummary> findActiveByOwner(UUID ownerId);

    WorkspaceSummary create(UUID ownerId, String name);
}
