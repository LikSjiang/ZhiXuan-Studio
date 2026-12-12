package com.zhixuan.studio.api.workbench.repository;

import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.CreateProjectRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.RestoreSnapshotRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SaveWorkbenchDocumentResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SnapshotDetail;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SnapshotSummary;
import com.zhixuan.studio.api.workbench.model.WorkbenchDocumentState;
import com.zhixuan.studio.api.workbench.model.WorkbenchProjectSummary;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkbenchRepository {

    List<WorkbenchProjectSummary> listByWorkspace(UUID workspaceId, boolean includeArchived);

    Optional<WorkbenchProjectSummary> findByIdAndWorkspace(UUID workspaceId, UUID projectId);

    Optional<WorkbenchDocumentState> findDocument(UUID workspaceId, UUID projectId);

    WorkbenchProjectSummary create(UUID workspaceId, CreateProjectRequest request, JsonNode document, int payloadBytes);

    WorkbenchProjectSummary updateMetadata(UUID workspaceId, UUID projectId, long baseRevision,
                                            String title, String authorName, String status);

    void archive(UUID workspaceId, UUID projectId);

    WorkbenchProjectSummary saveDocument(UUID workspaceId, UUID projectId, long baseRevision,
                                         JsonNode document, int payloadBytes);

    List<SnapshotSummary> listSnapshots(UUID workspaceId, UUID projectId, int limit, String reason);

    Optional<SnapshotDetail> findSnapshot(UUID workspaceId, UUID projectId, UUID snapshotId);

    SnapshotSummary createSnapshot(UUID workspaceId, UUID projectId, String reason, String label);

    SaveWorkbenchDocumentResponse restoreSnapshot(UUID workspaceId, UUID projectId, UUID snapshotId,
                                                  RestoreSnapshotRequest request);
}
