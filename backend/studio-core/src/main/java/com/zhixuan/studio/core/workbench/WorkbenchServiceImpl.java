package com.zhixuan.studio.core.workbench;

import com.zhixuan.studio.api.auth.model.AuthenticatedUser;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyCheckRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyCheckResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyIssue;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.CreateProjectRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.CreateSnapshotRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ImportPreview;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ProjectListResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.RestoreSnapshotRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SaveWorkbenchDocumentRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SaveWorkbenchDocumentResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SnapshotDetail;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SnapshotList;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.SnapshotSummary;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.UpdateProjectRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.WorkbenchBackup;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.WorkbenchDocumentResponse;
import com.zhixuan.studio.api.workbench.model.WorkbenchDocumentState;
import com.zhixuan.studio.api.workbench.model.WorkbenchProjectSummary;
import com.zhixuan.studio.api.workbench.repository.WorkbenchRepository;
import com.zhixuan.studio.api.workbench.service.WorkbenchService;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class WorkbenchServiceImpl implements WorkbenchService {

    private static final Set<String> PROJECT_STATUSES = Set.of("active", "archived");

    private final WorkbenchRepository repository;
    private final DefaultWorkbenchDocumentFactory documents;
    private final WorkbenchDocumentValidator validator;
    private final WorkbenchConsistencyChecker consistencyChecker;
    private final WorkbenchBackupService backupService;
    private final IdempotencyService idempotency;

    public WorkbenchServiceImpl(WorkbenchRepository repository,
                                DefaultWorkbenchDocumentFactory documents,
                                WorkbenchDocumentValidator validator,
                                WorkbenchConsistencyChecker consistencyChecker,
                                WorkbenchBackupService backupService,
                                IdempotencyService idempotency) {
        this.repository = repository;
        this.documents = documents;
        this.validator = validator;
        this.consistencyChecker = consistencyChecker;
        this.backupService = backupService;
        this.idempotency = idempotency;
    }

    @Override
    public ProjectListResponse list(AuthenticatedUser user, boolean includeArchived) {
        return new ProjectListResponse(repository.listByWorkspace(user.workspaceId(), includeArchived));
    }

    @Override
    public WorkbenchProjectSummary get(AuthenticatedUser user, UUID projectId) {
        return repository.findByIdAndWorkspace(user.workspaceId(), projectId)
                .orElseThrow(ApiException::notFound);
    }

    @Override
    @Transactional
    public WorkbenchProjectSummary create(AuthenticatedUser user, UUID idempotencyKey,
                                          CreateProjectRequest request) {
        return idempotency.execute(user.userId(), idempotencyKey, "POST", "/projects", request, 201, () -> {
            JsonNode document = documents.create(request.template());
            int payloadBytes = validator.validateAndMeasure(document);
            return repository.create(user.workspaceId(), request, document, payloadBytes);
        }, WorkbenchProjectSummary.class);
    }

    @Override
    @Transactional
    public WorkbenchProjectSummary update(AuthenticatedUser user, UUID idempotencyKey, UUID projectId,
                                          UpdateProjectRequest request) {
        if (!request.hasChanges()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                    "At least one project field must be supplied");
        }
        if (request.status() != null && !PROJECT_STATUSES.contains(request.status())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                    "Unsupported project status: " + request.status());
        }
        String path = "/projects/" + projectId;
        return idempotency.execute(user.userId(), idempotencyKey, "PATCH", path, request, 200, () -> {
            WorkbenchProjectSummary current = repository.findByIdAndWorkspace(user.workspaceId(), projectId)
                    .orElseThrow(ApiException::notFound);
            String title = request.title() == null ? current.title() : requireText(request.title(), "title");
            String authorName = request.authorName() == null
                    ? current.authorName()
                    : request.authorName().trim();
            String status = request.status() == null ? current.status() : request.status();
            return repository.updateMetadata(user.workspaceId(), projectId, request.baseRevision(),
                    title, authorName, status);
        }, WorkbenchProjectSummary.class);
    }

    @Override
    @Transactional
    public void archive(AuthenticatedUser user, UUID idempotencyKey, UUID projectId) {
        String path = "/projects/" + projectId;
        idempotency.execute(user.userId(), idempotencyKey, "DELETE", path, null, 204, () -> {
            repository.archive(user.workspaceId(), projectId);
            return null;
        }, Void.class);
    }

    @Override
    public WorkbenchDocumentResponse getDocument(AuthenticatedUser user, UUID projectId) {
        WorkbenchDocumentState state = repository.findDocument(user.workspaceId(), projectId)
                .orElseThrow(ApiException::notFound);
        return new WorkbenchDocumentResponse(projectId, state.revision(), state.schemaVersion(),
                state.document(), state.updatedAt());
    }

    @Override
    @Transactional
    public SaveWorkbenchDocumentResponse saveDocument(AuthenticatedUser user, UUID idempotencyKey, UUID projectId,
                                                      SaveWorkbenchDocumentRequest request) {
        String path = "/projects/" + projectId + "/document";
        return idempotency.execute(user.userId(), idempotencyKey, "PUT", path, request, 200, () -> {
            int payloadBytes = validator.validateAndMeasure(request.document());
            WorkbenchProjectSummary project = repository.saveDocument(
                    user.workspaceId(), projectId, request.baseRevision(), request.document(), payloadBytes);
            return new SaveWorkbenchDocumentResponse(project.id(), project.revision(), project.updatedAt());
        }, SaveWorkbenchDocumentResponse.class);
    }

    @Override
    public ConsistencyCheckResponse checkConsistency(AuthenticatedUser user, UUID projectId,
                                                     ConsistencyCheckRequest request) {
        WorkbenchDocumentState state = repository.findDocument(user.workspaceId(), projectId)
                .orElseThrow(ApiException::notFound);
        JsonNode document = request != null && request.document() != null && !request.document().isNull()
                ? request.document()
                : state.document();
        if (request != null && request.document() != null && !request.document().isNull()) {
            validator.validateAndMeasure(document);
        }
        List<ConsistencyIssue> issues = consistencyChecker.check(document);
        int errorCount = (int) issues.stream().filter(issue -> "error".equals(issue.severity())).count();
        int warningCount = issues.size() - errorCount;
        return new ConsistencyCheckResponse(Instant.now(), state.revision(), issues, errorCount, warningCount);
    }

    @Override
    public SnapshotList listSnapshots(AuthenticatedUser user, UUID projectId, int limit, String reason) {
        repository.findByIdAndWorkspace(user.workspaceId(), projectId).orElseThrow(ApiException::notFound);
        String normalizedReason = reason == null || reason.isBlank() ? null : reason.trim();
        if (normalizedReason != null && !Set.of("manual", "auto", "pre_restore", "pre_import").contains(normalizedReason)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Unsupported snapshot reason");
        }
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return new SnapshotList(repository.listSnapshots(user.workspaceId(), projectId, safeLimit, normalizedReason));
    }

    @Override
    public SnapshotDetail getSnapshot(AuthenticatedUser user, UUID projectId, UUID snapshotId) {
        return repository.findSnapshot(user.workspaceId(), projectId, snapshotId)
                .orElseThrow(ApiException::notFound);
    }

    @Override
    @Transactional
    public SnapshotSummary createSnapshot(AuthenticatedUser user, UUID idempotencyKey, UUID projectId,
                                          CreateSnapshotRequest request) {
        String label = request == null || request.label() == null ? "" : request.label().trim();
        if (label.length() > 120) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Snapshot label is too long");
        }
        String path = "/projects/" + projectId + "/snapshots";
        return idempotency.execute(user.userId(), idempotencyKey, "POST", path, request, 201,
                () -> repository.createSnapshot(user.workspaceId(), projectId, "manual", label),
                SnapshotSummary.class);
    }

    @Override
    @Transactional
    public SaveWorkbenchDocumentResponse restoreSnapshot(AuthenticatedUser user, UUID idempotencyKey, UUID projectId,
                                                           UUID snapshotId, RestoreSnapshotRequest request) {
        String path = "/projects/" + projectId + "/snapshots/" + snapshotId + "/restore";
        return idempotency.execute(user.userId(), idempotencyKey, "POST", path, request, 200,
                () -> repository.restoreSnapshot(user.workspaceId(), projectId, snapshotId, request),
                SaveWorkbenchDocumentResponse.class);
    }

    @Override
    public WorkbenchBackup exportJson(AuthenticatedUser user, UUID projectId) {
        WorkbenchProjectSummary project = repository.findByIdAndWorkspace(user.workspaceId(), projectId)
                .orElseThrow(ApiException::notFound);
        WorkbenchDocumentState state = repository.findDocument(user.workspaceId(), projectId)
                .orElseThrow(ApiException::notFound);
        return backupService.exportBackup(project, state.document());
    }

    @Override
    public String exportMarkdown(AuthenticatedUser user, UUID projectId) {
        WorkbenchProjectSummary project = repository.findByIdAndWorkspace(user.workspaceId(), projectId)
                .orElseThrow(ApiException::notFound);
        WorkbenchDocumentState state = repository.findDocument(user.workspaceId(), projectId)
                .orElseThrow(ApiException::notFound);
        return backupService.exportMarkdown(project, state.document());
    }

    @Override
    public String exportOutlineCsv(AuthenticatedUser user, UUID projectId) {
        WorkbenchDocumentState state = repository.findDocument(user.workspaceId(), projectId)
                .orElseThrow(ApiException::notFound);
        return backupService.exportOutlineCsv(state.document());
    }

    @Override
    public String exportChapterPack(AuthenticatedUser user, UUID projectId, String chapterId, String format) {
        WorkbenchDocumentState state = repository.findDocument(user.workspaceId(), projectId)
                .orElseThrow(ApiException::notFound);
        return backupService.exportChapterPack(state.document(), chapterId, format);
    }

    @Override
    public ImportPreview previewImport(AuthenticatedUser user, WorkbenchBackup backup) {
        return backupService.preview(backup);
    }

    @Override
    @Transactional
    public WorkbenchProjectSummary importProject(AuthenticatedUser user, UUID idempotencyKey, WorkbenchBackup backup) {
        return idempotency.execute(user.userId(), idempotencyKey, "POST", "/project-imports", backup, 201, () -> {
            JsonNode document = backupService.validateBackup(backup);
            int payloadBytes = validator.validateAndMeasure(document);
            CreateProjectRequest request = new CreateProjectRequest(
                    backup.project().title().trim(),
                    backup.project().authorName() == null ? "" : backup.project().authorName().trim(),
                    "blank");
            return repository.create(user.workspaceId(), request, document, payloadBytes);
        }, WorkbenchProjectSummary.class);
    }

    private String requireText(String value, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                    field + " must not be blank");
        }
        return trimmed;
    }
}
