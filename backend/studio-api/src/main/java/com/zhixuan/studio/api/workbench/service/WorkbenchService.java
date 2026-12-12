package com.zhixuan.studio.api.workbench.service;

import com.zhixuan.studio.api.auth.model.AuthenticatedUser;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyCheckRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyCheckResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.CreateProjectRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.CreateSnapshotRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ImportPreview;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.RestoreSnapshotRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SaveWorkbenchDocumentResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SnapshotDetail;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SnapshotList;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SnapshotSummary;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.WorkbenchBackup;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ProjectListResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SaveWorkbenchDocumentRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SaveWorkbenchDocumentResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.UpdateProjectRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.WorkbenchDocumentResponse;
import com.zhixuan.studio.api.workbench.model.WorkbenchProjectSummary;

import java.util.UUID;

public interface WorkbenchService {

    ProjectListResponse list(AuthenticatedUser user, boolean includeArchived);

    WorkbenchProjectSummary get(AuthenticatedUser user, UUID projectId);

    WorkbenchProjectSummary create(AuthenticatedUser user, UUID idempotencyKey, CreateProjectRequest request);

    WorkbenchProjectSummary update(AuthenticatedUser user, UUID idempotencyKey, UUID projectId,
                                   UpdateProjectRequest request);

    void archive(AuthenticatedUser user, UUID idempotencyKey, UUID projectId);

    WorkbenchDocumentResponse getDocument(AuthenticatedUser user, UUID projectId);

    SaveWorkbenchDocumentResponse saveDocument(AuthenticatedUser user, UUID idempotencyKey, UUID projectId,
                                               SaveWorkbenchDocumentRequest request);

    ConsistencyCheckResponse checkConsistency(AuthenticatedUser user, UUID projectId,
                                              ConsistencyCheckRequest request);

    SnapshotList listSnapshots(AuthenticatedUser user, UUID projectId, int limit, String reason);

    SnapshotDetail getSnapshot(AuthenticatedUser user, UUID projectId, UUID snapshotId);

    SnapshotSummary createSnapshot(AuthenticatedUser user, UUID idempotencyKey, UUID projectId,
                                   CreateSnapshotRequest request);

    SaveWorkbenchDocumentResponse restoreSnapshot(AuthenticatedUser user, UUID idempotencyKey, UUID projectId,
                                                   UUID snapshotId, RestoreSnapshotRequest request);

    WorkbenchBackup exportJson(AuthenticatedUser user, UUID projectId);

    String exportMarkdown(AuthenticatedUser user, UUID projectId);

    String exportOutlineCsv(AuthenticatedUser user, UUID projectId);

    String exportChapterPack(AuthenticatedUser user, UUID projectId, String chapterId, String format);

    ImportPreview previewImport(AuthenticatedUser user, WorkbenchBackup backup);

    WorkbenchProjectSummary importProject(AuthenticatedUser user, UUID idempotencyKey, WorkbenchBackup backup);
}
