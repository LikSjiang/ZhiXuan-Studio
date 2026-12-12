package com.zhixuan.studio.as.workbench;

import com.zhixuan.studio.api.auth.model.AuthenticatedUser;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyCheckRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ConsistencyCheckResponse;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.CreateProjectRequest;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.CreateSnapshotRequest;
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
import com.zhixuan.studio.api.workbench.model.WorkbenchProjectSummary;
import com.zhixuan.studio.api.workbench.service.WorkbenchService;
import com.zhixuan.studio.as.auth.AuthFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v2/projects")
public class WorkbenchController {

    private final WorkbenchService workbenchService;

    public WorkbenchController(WorkbenchService workbenchService) {
        this.workbenchService = workbenchService;
    }

    @GetMapping
    public ProjectListResponse list(@RequestParam(defaultValue = "false") boolean includeArchived,
                                    HttpServletRequest request) {
        return workbenchService.list(AuthFilter.currentUser(request), includeArchived);
    }

    @GetMapping("/{projectId}")
    public WorkbenchProjectSummary get(@PathVariable UUID projectId, HttpServletRequest request) {
        return workbenchService.get(AuthFilter.currentUser(request), projectId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkbenchProjectSummary create(@RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                          @Valid @RequestBody CreateProjectRequest body,
                                          HttpServletRequest request) {
        return workbenchService.create(AuthFilter.currentUser(request), idempotencyKey, body);
    }

    @PatchMapping("/{projectId}")
    public WorkbenchProjectSummary update(@PathVariable UUID projectId,
                                          @RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                          @Valid @RequestBody UpdateProjectRequest body,
                                          HttpServletRequest request) {
        return workbenchService.update(AuthFilter.currentUser(request), idempotencyKey, projectId, body);
    }

    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archive(@PathVariable UUID projectId,
                        @RequestHeader("Idempotency-Key") UUID idempotencyKey,
                        HttpServletRequest request) {
        workbenchService.archive(AuthFilter.currentUser(request), idempotencyKey, projectId);
    }

    @GetMapping("/{projectId}/document")
    public WorkbenchDocumentResponse getDocument(@PathVariable UUID projectId,
                                                 HttpServletRequest request) {
        return workbenchService.getDocument(AuthFilter.currentUser(request), projectId);
    }

    @PutMapping("/{projectId}/document")
    public SaveWorkbenchDocumentResponse saveDocument(@PathVariable UUID projectId,
                                                      @RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                                      @Valid @RequestBody SaveWorkbenchDocumentRequest body,
                                                      HttpServletRequest request) {
        return workbenchService.saveDocument(AuthFilter.currentUser(request), idempotencyKey, projectId, body);
    }

    @PostMapping("/{projectId}/consistency-checks")
    public ConsistencyCheckResponse checkConsistency(@PathVariable UUID projectId,
                                                     @RequestBody(required = false) ConsistencyCheckRequest body,
                                                     HttpServletRequest request) {
        return workbenchService.checkConsistency(AuthFilter.currentUser(request), projectId, body);
    }

    @GetMapping("/{projectId}/snapshots")
    public SnapshotList listSnapshots(@PathVariable UUID projectId,
                                      @RequestParam(defaultValue = "50") int limit,
                                      @RequestParam(required = false) String reason,
                                      HttpServletRequest request) {
        return workbenchService.listSnapshots(AuthFilter.currentUser(request), projectId, limit, reason);
    }

    @PostMapping("/{projectId}/snapshots")
    @ResponseStatus(HttpStatus.CREATED)
    public SnapshotSummary createSnapshot(@PathVariable UUID projectId,
                                          @RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                          @Valid @RequestBody(required = false) CreateSnapshotRequest body,
                                          HttpServletRequest request) {
        return workbenchService.createSnapshot(AuthFilter.currentUser(request), idempotencyKey, projectId,
                body == null ? new CreateSnapshotRequest(null) : body);
    }

    @GetMapping("/{projectId}/snapshots/{snapshotId}")
    public SnapshotDetail getSnapshot(@PathVariable UUID projectId,
                                      @PathVariable UUID snapshotId,
                                      HttpServletRequest request) {
        return workbenchService.getSnapshot(AuthFilter.currentUser(request), projectId, snapshotId);
    }

    @PostMapping("/{projectId}/snapshots/{snapshotId}/restore")
    public SaveWorkbenchDocumentResponse restoreSnapshot(@PathVariable UUID projectId,
                                                         @PathVariable UUID snapshotId,
                                                         @RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                                         @Valid @RequestBody RestoreSnapshotRequest body,
                                                         HttpServletRequest request) {
        return workbenchService.restoreSnapshot(AuthFilter.currentUser(request), idempotencyKey, projectId,
                snapshotId, body);
    }

    @GetMapping("/{projectId}/exports/json")
    public ResponseEntity<WorkbenchBackup> exportJson(@PathVariable UUID projectId, HttpServletRequest request) {
        WorkbenchBackup backup = workbenchService.exportJson(AuthFilter.currentUser(request), projectId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment("workbench-backup.json"))
                .contentType(MediaType.APPLICATION_JSON)
                .body(backup);
    }

    @GetMapping("/{projectId}/exports/markdown")
    public ResponseEntity<String> exportMarkdown(@PathVariable UUID projectId, HttpServletRequest request) {
        String markdown = workbenchService.exportMarkdown(AuthFilter.currentUser(request), projectId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment("workbench-settings.md"))
                .contentType(MediaType.parseMediaType("text/markdown;charset=UTF-8"))
                .body(markdown);
    }

    @GetMapping("/{projectId}/exports/outline.csv")
    public ResponseEntity<String> exportOutlineCsv(@PathVariable UUID projectId, HttpServletRequest request) {
        String csv = workbenchService.exportOutlineCsv(AuthFilter.currentUser(request), projectId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment("workbench-outline.csv"))
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(csv);
    }

    @GetMapping("/{projectId}/exports/chapter-packs/{chapterId}")
    public ResponseEntity<String> exportChapterPack(@PathVariable UUID projectId,
                                                     @PathVariable String chapterId,
                                                     @RequestParam(defaultValue = "txt") String format,
                                                     HttpServletRequest request) {
        String pack = workbenchService.exportChapterPack(AuthFilter.currentUser(request), projectId, chapterId, format);
        String extension = "markdown".equalsIgnoreCase(format) ? "md" : "txt";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment("chapter-pack." + extension))
                .contentType(MediaType.parseMediaType("text/plain;charset=UTF-8"))
                .body(pack);
    }

    private String attachment(String filename) {
        return ContentDisposition.attachment().filename(filename).build().toString();
    }
}
