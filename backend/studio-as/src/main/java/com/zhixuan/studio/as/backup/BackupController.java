package com.zhixuan.studio.as.backup;

import com.zhixuan.studio.api.backup.dto.BackupDtos.CreateBackupRequest;
import com.zhixuan.studio.api.backup.dto.BackupDtos.RestoreSwitchRequest;
import com.zhixuan.studio.api.backup.model.BackupModels.BackupJob;
import com.zhixuan.studio.api.backup.model.BackupModels.RestoreJob;
import com.zhixuan.studio.api.backup.model.BackupModels.StoredPackage;
import com.zhixuan.studio.api.backup.service.BackupService;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Preview;
import com.zhixuan.studio.as.auth.CurrentUsers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class BackupController {

    private final BackupService backups;

    public BackupController(BackupService backups) {
        this.backups = backups;
    }

    @PostMapping("/backups")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> create(@Valid @RequestBody CreateBackupRequest body, HttpServletRequest request) {
        var user = CurrentUsers.require(request);
        return response(backups.create(user.workspaceId(), user.userId(), user.deviceId(), body));
    }

    @GetMapping("/backups/{backupId}")
    public Map<String, Object> get(@PathVariable UUID backupId, HttpServletRequest request) {
        return response(backups.get(CurrentUsers.require(request).workspaceId(), backupId));
    }

    @PostMapping("/backups/{backupId}/email")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> retryEmail(@PathVariable UUID backupId, HttpServletRequest request) {
        return response(backups.retryEmail(CurrentUsers.require(request).workspaceId(), backupId));
    }

    @GetMapping("/backups/{backupId}/download")
    public ResponseEntity<Resource> download(@PathVariable UUID backupId, HttpServletRequest request) {
        StoredPackage stored = backups.download(CurrentUsers.require(request).workspaceId(), backupId);
        long size = stored.path().toFile().length();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(size)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("zhixuan-backup-" + backupId + ".zxb")
                        .build().toString())
                .body(new FileSystemResource(stored.path()));
    }

    @PostMapping(value = "/restores", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RestoreJob restore(@RequestParam("file") MultipartFile file,
                              @RequestParam("recoveryPassphrase") String recoveryPassphrase,
                              @RequestParam(defaultValue = "false") boolean verifyOnly,
                              HttpServletRequest request) throws IOException {
        var user = CurrentUsers.require(request);
        try (var input = file.getInputStream()) {
            return backups.restore(user.workspaceId(), input, file.getSize(), file.getOriginalFilename(),
                    recoveryPassphrase, verifyOnly, user.userId());
        }
    }

    @GetMapping("/restores/{restoreId}")
    public RestoreJob restore(@PathVariable UUID restoreId, HttpServletRequest request) {
        return backups.getRestore(CurrentUsers.require(request).workspaceId(), restoreId);
    }

    @PostMapping("/restores/{restoreId}/switch-previews")
    public Preview switchPreview(@PathVariable UUID restoreId, HttpServletRequest request) {
        return backups.createSwitchPreview(CurrentUsers.require(request).workspaceId(), restoreId);
    }

    @PostMapping("/restores/{restoreId}/switch")
    public BackupService.RestoreSwitchResult switchWorkspace(@PathVariable UUID restoreId,
                                                             @RequestBody RestoreSwitchRequest body,
                                                             HttpServletRequest request) {
        return backups.switchWorkspace(CurrentUsers.require(request).workspaceId(), restoreId, body);
    }

    private static Map<String, Object> response(BackupJob job) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("backupId", job.backupId());
        result.put("status", job.status());
        result.put("createdAt", job.createdAt());
        result.put("snapshotAt", job.snapshotAt());
        result.put("retentionDays", job.retentionDays());
        result.put("expiresAt", job.expiresAt());
        result.put("bookCount", job.bookCount());
        result.put("includesUnsyncedDevices", job.includesUnsyncedDevices());
        Map<String, Object> packageInfo = new LinkedHashMap<>();
        packageInfo.put("generated", job.packageInfo().generated());
        packageInfo.put("downloadable", job.packageInfo().downloadable());
        packageInfo.put("sizeBytes", job.packageInfo().sizeBytes());
        packageInfo.put("checksum", job.packageInfo().checksum());
        packageInfo.put("downloadPath", job.packageInfo().downloadPath());
        result.put("package", packageInfo);
        Map<String, Object> email = new LinkedHashMap<>();
        email.put("requested", job.email().requested());
        email.put("status", job.email().status());
        email.put("failureReason", job.email().failureReason());
        email.put("attemptedAt", job.email().attemptedAt());
        result.put("email", email);
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", job.error().code());
        error.put("message", job.error().message());
        result.put("error", error);
        return result;
    }
}
