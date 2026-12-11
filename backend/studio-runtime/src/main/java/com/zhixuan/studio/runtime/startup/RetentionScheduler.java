package com.zhixuan.studio.runtime.startup;

import com.zhixuan.studio.core.backup.BackupServiceImpl;
import com.zhixuan.studio.core.idempotency.IdempotencyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RetentionScheduler {

    private static final Logger log = LoggerFactory.getLogger(RetentionScheduler.class);

    private final BackupServiceImpl backups;
    private final IdempotencyService idempotency;

    public RetentionScheduler(BackupServiceImpl backups, IdempotencyService idempotency) {
        this.backups = backups;
        this.idempotency = idempotency;
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1M")
    public void purgeExpiredData() {
        try {
            backups.purgeExpired();
            idempotency.purgeExpired();
        } catch (RuntimeException ex) {
            log.error("Retention cleanup failed", ex);
        }
    }
}
