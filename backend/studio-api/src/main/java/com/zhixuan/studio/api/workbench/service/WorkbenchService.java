package com.zhixuan.studio.api.workbench.service;

import com.zhixuan.studio.api.auth.model.AuthenticatedUser;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyCheckRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyCheckResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.CreateProjectRequest;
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
}
