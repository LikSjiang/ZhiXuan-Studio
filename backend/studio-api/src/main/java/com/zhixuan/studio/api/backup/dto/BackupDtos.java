package com.zhixuan.studio.api.backup.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public final class BackupDtos {

    private BackupDtos() {
    }

    public record CreateBackupRequest(
            @Size(min = 12, max = 512) String recoveryPassphrase,
            boolean sendEmail,
            @Min(1) @Max(30) Integer retentionDays
    ) {
    }

    public record RestoreSwitchRequest(boolean confirmed, String previewId, String fingerprint) {
    }
}
