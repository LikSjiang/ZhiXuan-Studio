package com.zhixuan.studio.api.backup.service;

import com.zhixuan.studio.api.backup.dto.BackupDtos.CreateBackupRequest;
import com.zhixuan.studio.api.backup.dto.BackupDtos.RestoreSwitchRequest;
import com.zhixuan.studio.api.backup.model.BackupModels.BackupJob;
import com.zhixuan.studio.api.backup.model.BackupModels.RestoreJob;
import com.zhixuan.studio.api.backup.model.BackupModels.StoredPackage;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Preview;

import java.io.InputStream;
import java.util.UUID;

public interface BackupService {

    BackupJob create(UUID workspaceId, UUID userId, UUID deviceId, CreateBackupRequest request);

    BackupJob get(UUID workspaceId, UUID backupId);

    StoredPackage download(UUID workspaceId, UUID backupId);

    BackupJob retryEmail(UUID workspaceId, UUID backupId);

    RestoreJob restore(UUID workspaceId, InputStream packageStream, long packageSize, String filename,
                       String recoveryPassphrase, boolean verifyOnly, UUID userId);

    RestoreJob getRestore(UUID workspaceId, UUID restoreId);

    Preview createSwitchPreview(UUID workspaceId, UUID restoreId);

    RestoreSwitchResult switchWorkspace(UUID workspaceId, UUID restoreId, RestoreSwitchRequest request);

    record RestoreSwitchResult(UUID activeWorkspaceId, UUID previousWorkspaceId) {
    }
}
