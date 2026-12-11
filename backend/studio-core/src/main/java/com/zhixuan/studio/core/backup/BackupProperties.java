package com.zhixuan.studio.core.backup;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "studio.backup")
public record BackupProperties(
        boolean enabled,
        String storageDirectory,
        int retentionDays,
        long maxPackageBytes,
        boolean smtpEnabled
) {

    public BackupProperties {
        if (storageDirectory == null || storageDirectory.isBlank()) {
            storageDirectory = "./data/backups";
        }
        if (retentionDays < 1 || retentionDays > 30) {
            retentionDays = 7;
        }
        if (maxPackageBytes <= 0) {
            maxPackageBytes = 2L * 1024 * 1024 * 1024;
        }
    }
}
