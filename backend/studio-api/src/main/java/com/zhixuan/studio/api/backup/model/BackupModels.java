package com.zhixuan.studio.api.backup.model;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class BackupModels {

    private BackupModels() {
    }

    public record BackupPackage(boolean generated, boolean downloadable, Long sizeBytes, String checksum,
                                String downloadPath) {
    }

    public record BackupEmail(boolean requested, String status, String failureReason, Instant attemptedAt) {
    }

    public record BackupError(String code, String message) {
    }

    public record BackupJob(UUID backupId, String status, Instant createdAt, Instant snapshotAt, int retentionDays,
                            Instant expiresAt, Integer bookCount, boolean includesUnsyncedDevices,
                            BackupPackage packageInfo, BackupEmail email, BackupError error) {
    }

    public record Verification(boolean formatValid, boolean integrityValid, boolean passphraseValid,
                               boolean schemaCompatible, Integer backupSchemaVersion, List<Object> booksIncluded,
                               List<String> reconfigurationRequired) {
    }

    public record RestoreCheck(String name, boolean passed, String detail) {
    }

    public record RestoreError(String code, String message) {
    }

    public record RestoreJob(UUID restoreId, String status, Instant sourceBackupAt, Verification verification,
                             UUID workspaceCopyId, List<RestoreCheck> checks, RestoreError error) {
    }

    public record StoredPackage(BackupJob job, Path path) {
    }
}
