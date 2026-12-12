package com.zhixuan.studio.as.workbench;

import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.ImportPreview;
import com.zhixuan.studio.api.workbench.dto.WorkbenchDtos.WorkbenchBackup;
import com.zhixuan.studio.api.workbench.model.WorkbenchProjectSummary;
import com.zhixuan.studio.api.workbench.service.WorkbenchService;
import com.zhixuan.studio.as.auth.AuthFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v2")
public class ProjectImportController {

    private final WorkbenchService workbenchService;

    public ProjectImportController(WorkbenchService workbenchService) {
        this.workbenchService = workbenchService;
    }

    @PostMapping("/project-imports/preview")
    public ImportPreview preview(@Valid @RequestBody WorkbenchBackup backup, HttpServletRequest request) {
        return workbenchService.previewImport(AuthFilter.currentUser(request), backup);
    }

    @PostMapping("/project-imports")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkbenchProjectSummary importProject(@RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                                 @Valid @RequestBody WorkbenchBackup backup,
                                                 HttpServletRequest request) {
        return workbenchService.importProject(AuthFilter.currentUser(request), idempotencyKey, backup);
    }
}
