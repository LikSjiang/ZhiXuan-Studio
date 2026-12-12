package com.zhixuan.studio.as.workbench;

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
import com.zhixuan.studio.api.workbench.service.WorkbenchService;
import com.zhixuan.studio.as.auth.AuthFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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
}
