package com.zhixuan.studio.core.backup;

import com.zhixuan.studio.api.backup.dto.BackupDtos.CreateBackupRequest;
import com.zhixuan.studio.api.backup.dto.BackupDtos.RestoreSwitchRequest;
import com.zhixuan.studio.api.backup.model.BackupModels.BackupEmail;
import com.zhixuan.studio.api.backup.model.BackupModels.BackupError;
import com.zhixuan.studio.api.backup.model.BackupModels.BackupJob;
import com.zhixuan.studio.api.backup.model.BackupModels.BackupPackage;
import com.zhixuan.studio.api.backup.model.BackupModels.RestoreCheck;
import com.zhixuan.studio.api.backup.model.BackupModels.RestoreError;
import com.zhixuan.studio.api.backup.model.BackupModels.RestoreJob;
import com.zhixuan.studio.api.backup.model.BackupModels.StoredPackage;
import com.zhixuan.studio.api.backup.model.BackupModels.Verification;
import com.zhixuan.studio.api.backup.service.BackupService;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Preview;
import com.zhixuan.studio.api.chapter.model.ChapterModels.PreviewChange;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.core.jdbc.JdbcTime;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class BackupServiceImpl implements BackupService {

    private static final int BACKUP_SCHEMA_VERSION = 1;
    private static final DateTimeFormatter COPY_NAME_TIME = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);

    private final JdbcClient jdbcClient;
    private final JsonMapper jsonMapper;
    private final BackupProperties properties;
    private final BackupCrypto crypto;
    private final WorkspaceSnapshotService snapshots;
    private final TransactionTemplate switchTransaction;

    public BackupServiceImpl(JdbcClient jdbcClient, JsonMapper jsonMapper, BackupProperties properties,
                             BackupCrypto crypto, WorkspaceSnapshotService snapshots,
                             PlatformTransactionManager transactionManager) {
        this.jdbcClient = jdbcClient;
        this.jsonMapper = jsonMapper;
        this.properties = properties;
        this.crypto = crypto;
        this.snapshots = snapshots;
        this.switchTransaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public BackupJob create(UUID workspaceId, UUID userId, UUID deviceId, CreateBackupRequest request) {
        requireEnabled();
        validatePassphrase(request.recoveryPassphrase());
        if (hasOpenConflicts(workspaceId) || hasUnsyncedChanges(workspaceId, deviceId)) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                    "Sync pending changes or conflicts before creating a backup");
        }
        int retentionDays = request.retentionDays() == null ? properties.retentionDays() : request.retentionDays();
        if (retentionDays < 1 || retentionDays > 30) {
            throw validation("retentionDays must be between 1 and 30");
        }
        UUID backupId = UUID.randomUUID();
        Instant now = Instant.now();
        boolean emailRequested = request.sendEmail();
        jdbcClient.sql("""
                        insert into backup_job
                            (id, workspace_id, requested_by, device_id, status, retention_days, created_at,
                             email_requested, email_status)
                        values (:id, :workspaceId, :userId, :deviceId, 'generating', :retentionDays, :createdAt,
                                :emailRequested, :emailStatus)
                        """)
                .param("id", backupId)
                .param("workspaceId", workspaceId)
                .param("userId", userId)
                .param("deviceId", deviceId)
                .param("retentionDays", retentionDays)
                .param("createdAt", JdbcTime.utc(now))
                .param("emailRequested", emailRequested)
                .param("emailStatus", emailRequested ? "failed" : "not_requested")
                .update();
        try {
            WorkspaceSnapshot snapshot = snapshots.capture(workspaceId);
            byte[] plaintext = jsonMapper.writeValueAsBytes(snapshot);
            Path directory = storageDirectory();
            Files.createDirectories(directory);
            Path packagePath = directory.resolve("backup-" + backupId + ".zxb").normalize();
            if (!packagePath.startsWith(directory)) {
                throw new IllegalStateException("Backup storage path escaped the configured directory");
            }
            try (OutputStream output = Files.newOutputStream(packagePath, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                crypto.encrypt(plaintext, request.recoveryPassphrase().toCharArray(), BACKUP_SCHEMA_VERSION, now, output);
            }
            long size = Files.size(packagePath);
            if (size > properties.maxPackageBytes()) {
                Files.deleteIfExists(packagePath);
                throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, ErrorCode.PAYLOAD_TOO_LARGE,
                        "Backup package exceeds the configured size limit");
            }
            String checksum = fileChecksum(packagePath);
            Instant expiresAt = now.plus(retentionDays, ChronoUnit.DAYS);
            jdbcClient.sql("""
                            update backup_job
                            set status = 'ready', snapshot_at = :snapshotAt, book_count = :bookCount,
                                includes_unsynced_devices = false, completed_at = :completedAt,
                                expires_at = :expiresAt,
                                email_attempted_at = case when email_requested then :completedAt else null end,
                                email_failure_reason = case when email_requested then 'SMTP is not configured' else null end
                            where id = :backupId
                            """)
                    .param("snapshotAt", JdbcTime.utc(snapshot.createdAt()))
                    .param("bookCount", snapshot.books().size())
                    .param("completedAt", JdbcTime.utc(Instant.now()))
                    .param("expiresAt", JdbcTime.utc(expiresAt))
                    .param("backupId", backupId)
                    .update();
            jdbcClient.sql("""
                            insert into backup_package (backup_id, storage_path, size_bytes, checksum)
                            values (:backupId, :storagePath, :sizeBytes, :checksum)
                            """)
                    .param("backupId", backupId)
                    .param("storagePath", packagePath.toString())
                    .param("sizeBytes", size)
                    .param("checksum", checksum)
                    .update();
        } catch (RuntimeException | IOException ex) {
            jdbcClient.sql("""
                            update backup_job set status = 'failed', error_code = :code, error_message = :message,
                                                  completed_at = now()
                            where id = :backupId
                            """)
                    .param("code", ex instanceof ApiException api ? api.code().name() : ErrorCode.INTERNAL_ERROR.name())
                    .param("message", ex.getMessage())
                    .param("backupId", backupId)
                    .update();
            if (ex instanceof ApiException api) {
                throw api;
            }
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
                    "Backup generation failed");
        }
        return get(workspaceId, backupId);
    }

    @Override
    public BackupJob get(UUID workspaceId, UUID backupId) {
        return jdbcClient.sql("""
                        select j.id, j.status, j.created_at, j.snapshot_at, j.retention_days, j.expires_at,
                               j.book_count, j.includes_unsynced_devices, j.error_code, j.error_message,
                               j.email_requested, j.email_status, j.email_failure_reason, j.email_attempted_at,
                               p.storage_path, p.size_bytes, p.checksum
                        from backup_job j
                        left join backup_package p on p.backup_id = j.id
                        where j.id = :backupId and j.workspace_id = :workspaceId
                        """)
                .param("backupId", backupId)
                .param("workspaceId", workspaceId)
                .query((rs, rowNum) -> mapJob(rs))
                .optional()
                .orElseThrow(ApiException::notFound);
    }

    @Override
    public StoredPackage download(UUID workspaceId, UUID backupId) {
        PackageRow row = jdbcClient.sql("""
                        select j.id, j.status, j.expires_at, p.storage_path
                        from backup_job j
                        join backup_package p on p.backup_id = j.id
                        where j.id = :backupId and j.workspace_id = :workspaceId
                        """)
                .param("backupId", backupId)
                .param("workspaceId", workspaceId)
                .query((rs, rowNum) -> new PackageRow(
                        rs.getObject("id", UUID.class), rs.getString("status"), instant(rs, "expires_at"),
                        rs.getString("storage_path")))
                .optional()
                .orElseThrow(ApiException::notFound);
        if (!"ready".equals(row.status())) {
            throw ApiException.notFound();
        }
        if (row.expiresAt() != null && !row.expiresAt().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.GONE, ErrorCode.RETENTION_EXPIRED, "Backup package has expired");
        }
        Path path = Path.of(row.storagePath()).toAbsolutePath().normalize();
        if (!Files.isRegularFile(path)) {
            throw ApiException.notFound();
        }
        return new StoredPackage(get(workspaceId, backupId), path);
    }

    @Override
    public BackupJob retryEmail(UUID workspaceId, UUID backupId) {
        get(workspaceId, backupId);
        if (!properties.smtpEnabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.DEPENDENCY_FAILED,
                    "SMTP delivery is not configured");
        }
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.DEPENDENCY_FAILED,
                "SMTP delivery is not available in stage A");
    }

    @Override
    public RestoreJob restore(UUID workspaceId, InputStream packageStream, long packageSize, String filename,
                              String recoveryPassphrase, boolean verifyOnly, UUID userId) {
        requireEnabled();
        validatePassphrase(recoveryPassphrase);
        UUID restoreId = UUID.randomUUID();
        Instant now = Instant.now();
        jdbcClient.sql("""
                        insert into restore_job
                            (id, workspace_id, status, verify_only, verification, checks, created_at)
                        values (:id, :workspaceId, 'verifying', :verifyOnly, '{}'::jsonb, '[]'::jsonb, :createdAt)
                        """)
                .param("id", restoreId)
                .param("workspaceId", workspaceId)
                .param("verifyOnly", verifyOnly)
                .param("createdAt", JdbcTime.utc(now))
                .update();
        Path temporary = null;
        try {
            temporary = Files.createTempFile("zhixuan-restore-", ".zxb");
            copyLimited(packageStream, temporary);
            BackupCrypto.DecryptedBackup decrypted;
            try {
                decrypted = crypto.decrypt(Files.newInputStream(temporary), recoveryPassphrase.toCharArray());
            } catch (BackupCryptoException ex) {
                boolean formatValid = ex.kind() != BackupCryptoException.Kind.FORMAT;
                Verification verification = new Verification(formatValid, false, false, false, null,
                        List.of(), reconfigurationRequired());
                List<RestoreCheck> checks = List.of(
                        new RestoreCheck("format", formatValid, ex.getMessage()),
                        new RestoreCheck("integrity", false, ex.getMessage()),
                        new RestoreCheck("passphrase", false, "The recovery passphrase could not be verified"),
                        new RestoreCheck("schema", false, "Schema compatibility was not checked"));
                failRestore(restoreId, "BACKUP_VERIFICATION_FAILED", ex.getMessage(), verification, checks);
                return getRestore(workspaceId, restoreId);
            }
            return completeRestore(workspaceId, userId, restoreId, decrypted, verifyOnly);
        } catch (IOException ex) {
            Verification verification = new Verification(false, false, false, false, null, List.of(),
                    reconfigurationRequired());
            failRestore(restoreId, "BACKUP_IO_FAILED", "Backup package could not be read", verification, List.of());
            return getRestore(workspaceId, restoreId);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private RestoreJob completeRestore(UUID workspaceId, UUID userId, UUID restoreId,
                                       BackupCrypto.DecryptedBackup decrypted, boolean verifyOnly) {
        int headerSchema = decrypted.header().schemaVersion();
        boolean schemaCompatible = headerSchema >= 1 && headerSchema <= BACKUP_SCHEMA_VERSION;
        WorkspaceSnapshot snapshot;
        try {
            snapshot = jsonMapper.readValue(decrypted.plaintext(), WorkspaceSnapshot.class);
        } catch (RuntimeException ex) {
            Verification verification = new Verification(true, false, true, false, headerSchema,
                    List.of(), reconfigurationRequired());
            List<RestoreCheck> checks = List.of(
                    new RestoreCheck("format", true, "Encrypted package header is valid"),
                    new RestoreCheck("integrity", false, "Decrypted snapshot is malformed"),
                    new RestoreCheck("passphrase", true, "The recovery passphrase decrypted the package"),
                    new RestoreCheck("schema", false, "Snapshot schema could not be read"));
            failRestore(restoreId, "BACKUP_SNAPSHOT_INVALID", "Decrypted snapshot is malformed",
                    verification, checks);
            return getRestore(workspaceId, restoreId);
        }
        List<Object> books = snapshot.books() == null ? List.of() : snapshot.books().stream()
                .map(book -> (Object) Map.of("title", book.title(), "chapterCount", book.chapters() == null
                        ? 0 : book.chapters().size()))
                .toList();
        Verification verification = new Verification(true, true, true, schemaCompatible, headerSchema,
                books, reconfigurationRequired());
        List<RestoreCheck> checks = List.of(
                new RestoreCheck("format", true, "Encrypted package format is valid"),
                new RestoreCheck("integrity", true, "All encrypted chunks passed integrity checks"),
                new RestoreCheck("passphrase", true, "The recovery passphrase decrypted the package"),
                new RestoreCheck("schema", schemaCompatible,
                        schemaCompatible ? "Snapshot schema is compatible"
                                : "Snapshot schema is newer than this server"));
        if (!schemaCompatible) {
            failRestore(restoreId, "BACKUP_SCHEMA_UNSUPPORTED", "Snapshot schema is not supported",
                    verification, checks);
            return getRestore(workspaceId, restoreId);
        }
        if (verifyOnly) {
            updateRestoreReady(restoreId, null, headerSchema, decrypted.header().createdAt(),
                    verification, checks);
            return getRestore(workspaceId, restoreId);
        }
        UUID targetWorkspaceId;
        try {
            targetWorkspaceId = snapshots.importCopy(userId, "恢复副本 " + COPY_NAME_TIME.format(Instant.now()), snapshot);
        } catch (RuntimeException ex) {
            failRestore(restoreId, "BACKUP_IMPORT_FAILED", "Isolated workspace import failed",
                    verification, checks);
            return getRestore(workspaceId, restoreId);
        }
        updateRestoreReady(restoreId, targetWorkspaceId, headerSchema, decrypted.header().createdAt(),
                verification, checks);
        return getRestore(workspaceId, restoreId);
    }

    private void updateRestoreReady(UUID restoreId, UUID targetWorkspaceId, int schemaVersion,
                                    Instant backupCreatedAt, Verification verification,
                                    List<RestoreCheck> checks) {
        jdbcClient.sql("""
                        update restore_job
                        set status = 'ready', target_workspace_id = :targetWorkspaceId,
                            backup_schema_version = :schemaVersion, backup_created_at = :backupCreatedAt,
                            verification = :verification::jsonb, checks = :checks::jsonb, completed_at = now()
                        where id = :restoreId
                        """)
                .param("targetWorkspaceId", targetWorkspaceId)
                .param("schemaVersion", schemaVersion)
                .param("backupCreatedAt", JdbcTime.utc(backupCreatedAt))
                .param("verification", jsonMapper.writeValueAsString(verification))
                .param("checks", jsonMapper.writeValueAsString(checks))
                .param("restoreId", restoreId)
                .update();
    }

    @Override
    public RestoreJob getRestore(UUID workspaceId, UUID restoreId) {
        return jdbcClient.sql("""
                        select id, status, verify_only, backup_schema_version, backup_created_at,
                               verification::text as verification, checks::text as checks,
                               target_workspace_id, error_code, error_message
                        from restore_job
                        where id = :restoreId and workspace_id = :workspaceId
                        """)
                .param("restoreId", restoreId)
                .param("workspaceId", workspaceId)
                .query((rs, rowNum) -> new RestoreJob(
                        rs.getObject("id", UUID.class),
                        rs.getString("status"),
                        instant(rs, "backup_created_at"),
                        jsonMapper.readValue(rs.getString("verification"), Verification.class),
                        rs.getObject("target_workspace_id", UUID.class),
                        jsonMapper.readValue(rs.getString("checks"),
                                new tools.jackson.core.type.TypeReference<List<RestoreCheck>>() {
                                }),
                        rs.getString("error_code") == null ? new RestoreError(null, null)
                                : new RestoreError(rs.getString("error_code"), rs.getString("error_message"))))
                .optional()
                .orElseThrow(ApiException::notFound);
    }

    @Override
    public Preview createSwitchPreview(UUID workspaceId, UUID restoreId) {
        RestoreRow restore = requireReadyRestore(workspaceId, restoreId);
        UUID activeWorkspaceId = activeWorkspace(restore.workspaceId());
        if (activeWorkspaceId.equals(restore.targetWorkspaceId())) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                    "The restored workspace is already active");
        }
        Instant expiresAt = Instant.now().plus(10, ChronoUnit.MINUTES);
        String fingerprint = sha256(restoreId + ":" + restore.targetWorkspaceId() + ":"
                + activeWorkspaceId + ":" + expiresAt);
        UUID previewId = UUID.randomUUID();
        List<PreviewChange> changes = List.of(
                new PreviewChange("stateChange", "workspace", restore.targetWorkspaceId(),
                        Map.of("active", false), Map.of("active", true)),
                new PreviewChange("stateChange", "workspace", activeWorkspaceId,
                        Map.of("active", true), Map.of("active", false)));
        jdbcClient.sql("""
                        insert into restore_switch_preview
                            (id, workspace_id, restore_id, target_workspace_id, fingerprint, changes, issues,
                             expires_at)
                        values (:id, :workspaceId, :restoreId, :targetWorkspaceId, :fingerprint, :changes::jsonb,
                                '[]'::jsonb, :expiresAt)
                        """)
                .param("id", previewId)
                .param("workspaceId", workspaceId)
                .param("restoreId", restoreId)
                .param("targetWorkspaceId", restore.targetWorkspaceId())
                .param("fingerprint", fingerprint)
                .param("changes", jsonMapper.writeValueAsString(changes))
                .param("expiresAt", JdbcTime.utc(expiresAt))
                .update();
        return new Preview(previewId, "READY", 0, fingerprint, expiresAt, changes, List.of());
    }

    @Override
    public RestoreSwitchResult switchWorkspace(UUID workspaceId, UUID restoreId,
                                                RestoreSwitchRequest request) {
        if (!request.confirmed()) {
            throw validation("Workspace switch must be confirmed");
        }
        UUID previewId;
        try {
            previewId = UUID.fromString(request.previewId());
        } catch (RuntimeException ex) {
            throw validation("previewId must be a UUID");
        }
        SwitchPreviewRow preview = jdbcClient.sql("""
                        select p.id, p.fingerprint, p.expires_at, p.target_workspace_id, p.workspace_id,
                               r.status
                        from restore_switch_preview p
                        join restore_job r on r.id = p.restore_id
                        where p.id = :previewId and p.workspace_id = :workspaceId and p.restore_id = :restoreId
                        """)
                .param("previewId", previewId)
                .param("workspaceId", workspaceId)
                .param("restoreId", restoreId)
                .query((rs, rowNum) -> new SwitchPreviewRow(
                        rs.getObject("id", UUID.class), rs.getString("fingerprint"), instant(rs, "expires_at"),
                        rs.getObject("target_workspace_id", UUID.class), rs.getObject("workspace_id", UUID.class),
                        rs.getString("status")))
                .optional()
                .orElseThrow(ApiException::notFound);
        if (!"ready".equals(preview.restoreStatus())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.VALIDATION_ERROR,
                    "Restore is not ready to switch");
        }
        if (preview.expiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.PREVIEW_STALE, "Switch preview has expired");
        }
        if (!preview.fingerprint().equals(request.fingerprint())) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.PREVIEW_STALE,
                    "Switch preview fingerprint mismatch");
        }
        UUID targetWorkspaceId = preview.targetWorkspaceId();
        jdbcClient.sql("update workspace set switching = true where id = :workspaceId")
                .param("workspaceId", workspaceId)
                .update();
        try {
            RestoreSwitchResult result = switchTransaction.execute(status -> {
                int deactivated = jdbcClient.sql("""
                                update workspace set is_active = false, switching = false
                                where id = :workspaceId and is_active
                                """)
                        .param("workspaceId", workspaceId)
                        .update();
                int activated = jdbcClient.sql("""
                                update workspace set is_active = true, switching = false
                                where id = :targetWorkspaceId and not is_active
                                """)
                        .param("targetWorkspaceId", targetWorkspaceId)
                        .update();
                if (deactivated != 1 || activated != 1) {
                    throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                            "Active workspace changed while switching");
                }
                return new RestoreSwitchResult(targetWorkspaceId, workspaceId);
            });
            if (result == null) {
                throw new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                        "Workspace switch did not complete");
            }
            return result;
        } catch (RuntimeException ex) {
            jdbcClient.sql("update workspace set switching = false where id = :workspaceId")
                    .param("workspaceId", workspaceId)
                    .update();
            throw ex;
        }
    }

    public void purgeExpired() {
        purgeExpiredRevisions();
        purgeExpiredRecycle();
        purgeExpiredBackups();
    }

    private void purgeExpiredRevisions() {
        jdbcClient.sql("""
                        update document d set current_revision_id = null
                        where current_revision_id in (
                            select id from document_revision
                            where pinned = false and purge_after is not null and purge_after < now())
                        """)
                .update();
        jdbcClient.sql("""
                        delete from document_revision
                        where pinned = false and purge_after is not null and purge_after < now()
                        """)
                .update();
    }

    private void purgeExpiredRecycle() {
        jdbcClient.sql("delete from recycle_entry where purge_at < now()").update();
    }

    private void purgeExpiredBackups() {
        List<Path> files = jdbcClient.sql("""
                        select p.storage_path from backup_package p
                        join backup_job j on j.id = p.backup_id
                        where j.expires_at is not null and j.expires_at < now()
                        """)
                .query(String.class)
                .list()
                .stream()
                .map(value -> Path.of(value).toAbsolutePath().normalize())
                .toList();
        for (Path file : files) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
            }
        }
        jdbcClient.sql("delete from backup_job where expires_at is not null and expires_at < now()").update();
    }

    private RestoreRow requireReadyRestore(UUID workspaceId, UUID restoreId) {
        return jdbcClient.sql("""
                        select id, workspace_id, target_workspace_id, status, verify_only
                        from restore_job
                        where id = :restoreId and workspace_id = :workspaceId
                        """)
                .param("restoreId", restoreId)
                .param("workspaceId", workspaceId)
                .query((rs, rowNum) -> new RestoreRow(
                        rs.getObject("id", UUID.class), rs.getObject("workspace_id", UUID.class),
                        rs.getObject("target_workspace_id", UUID.class), rs.getString("status"),
                        rs.getBoolean("verify_only")))
                .optional()
                .filter(row -> "ready".equals(row.status()) && !row.verifyOnly() && row.targetWorkspaceId() != null)
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.VALIDATION_ERROR,
                        "Restore has not produced a switchable workspace copy"));
    }

    private UUID activeWorkspace(UUID ownerWorkspaceId) {
        return jdbcClient.sql("""
                        select active.id
                        from workspace active
                        join workspace source on source.id = :workspaceId
                        where active.owner_id = source.owner_id and active.is_active
                        """)
                .param("workspaceId", ownerWorkspaceId)
                .query(UUID.class)
                .optional()
                .orElseThrow(ApiException::notFound);
    }

    private void failRestore(UUID restoreId, String code, String message, Verification verification,
                             List<RestoreCheck> checks) {
        jdbcClient.sql("""
                        update restore_job
                        set status = 'failed', backup_schema_version = :schemaVersion,
                            verification = :verification::jsonb, checks = :checks::jsonb,
                            error_code = :code, error_message = :message, completed_at = now()
                        where id = :restoreId
                        """)
                .param("schemaVersion", verification.backupSchemaVersion())
                .param("verification", jsonMapper.writeValueAsString(verification))
                .param("checks", jsonMapper.writeValueAsString(checks))
                .param("code", code)
                .param("message", message)
                .param("restoreId", restoreId)
                .update();
    }

    private BackupJob mapJob(ResultSet rs) throws SQLException {
        UUID backupId = rs.getObject("id", UUID.class);
        String storagePath = rs.getString("storage_path");
        boolean generated = "ready".equals(rs.getString("status")) && storagePath != null;
        BackupPackage packageInfo = new BackupPackage(generated, generated, (Long) rs.getObject("size_bytes"),
                rs.getString("checksum"), generated ? "/api/v1/backups/" + backupId + "/download" : null);
        boolean emailRequested = rs.getBoolean("email_requested");
        BackupEmail email = new BackupEmail(emailRequested,
                emailRequested ? rs.getString("email_status") : "not_requested",
                rs.getString("email_failure_reason"), instant(rs, "email_attempted_at"));
        BackupError error = rs.getString("error_code") == null ? new BackupError(null, null)
                : new BackupError(rs.getString("error_code"), rs.getString("error_message"));
        return new BackupJob(backupId, rs.getString("status"), instant(rs, "created_at"),
                instant(rs, "snapshot_at"), rs.getInt("retention_days"), instant(rs, "expires_at"),
                rs.getObject("book_count", Integer.class), rs.getBoolean("includes_unsynced_devices"),
                packageInfo, email, error);
    }

    private boolean hasOpenConflicts(UUID workspaceId) {
        return jdbcClient.sql("""
                        select exists(select 1 from sync_conflict
                                      where workspace_id = :workspaceId and status = 'open')
                        """)
                .param("workspaceId", workspaceId)
                .query(Boolean.class)
                .single();
    }

    private boolean hasUnsyncedChanges(UUID workspaceId, UUID deviceId) {
        if (deviceId == null) {
            return false;
        }
        return jdbcClient.sql("""
                        select exists(
                            select 1 from sync_cursor c
                            where c.workspace_id = :workspaceId and c.device_id = :deviceId
                              and exists (select 1 from sync_change s
                                          where s.workspace_id = c.workspace_id and s.book_id = c.book_id
                                            and s.seq > c.cursor))
                        """)
                .param("workspaceId", workspaceId)
                .param("deviceId", deviceId)
                .query(Boolean.class)
                .single();
    }

    private void copyLimited(InputStream input, Path target) throws IOException {
        try (OutputStream output = Files.newOutputStream(target, StandardOpenOption.TRUNCATE_EXISTING)) {
            byte[] buffer = new byte[64 * 1024];
            long total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > properties.maxPackageBytes()) {
                    throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, ErrorCode.PAYLOAD_TOO_LARGE,
                            "Backup package exceeds the configured size limit");
                }
                output.write(buffer, 0, read);
            }
        }
    }

    private Path storageDirectory() {
        return Path.of(properties.storageDirectory()).toAbsolutePath().normalize();
    }

    private void requireEnabled() {
        if (!properties.enabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.DEPENDENCY_FAILED,
                    "Backup and restore are disabled; set ZX_BACKUP_ENABLED=true to enable them");
        }
    }

    private static void validatePassphrase(String passphrase) {
        if (passphrase == null || passphrase.length() < 12 || passphrase.length() > 512) {
            throw validation("recoveryPassphrase must be between 12 and 512 characters");
        }
    }

    private static List<String> reconfigurationRequired() {
        return List.of("SMTP 邮件投递", "AI 服务凭据", "外部附件存储");
    }

    private static String fileChecksum(Path path) throws IOException {
        try (DigestInputStream input = new DigestInputStream(Files.newInputStream(path),
                MessageDigest.getInstance("SHA-256"))) {
            byte[] buffer = new byte[64 * 1024];
            while (input.read(buffer) != -1) {
                // DigestInputStream updates the checksum while reading.
            }
            return HexFormat.of().formatHex(input.getMessageDigest().digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        java.sql.Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static ApiException validation(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, message);
    }

    private record PackageRow(UUID backupId, String status, Instant expiresAt, String storagePath) {
    }

    private record RestoreRow(UUID id, UUID workspaceId, UUID targetWorkspaceId, String status, boolean verifyOnly) {
    }

    private record SwitchPreviewRow(UUID id, String fingerprint, Instant expiresAt, UUID targetWorkspaceId,
                                    UUID workspaceId, String restoreStatus) {
    }
}
