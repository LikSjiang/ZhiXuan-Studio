package com.zhixuan.studio.core.chapter;

import java.time.Duration;
import java.time.Instant;

public final class RevisionPolicy {

    public static final Duration AUTOSAVE_SNAPSHOT_INTERVAL = Duration.ofMinutes(5);

    private RevisionPolicy() {
    }

    public static boolean shouldSnapshot(String saveReason, Instant latestRevisionCreatedAt, Instant now) {
        if (!"autosave".equals(saveReason)) {
            return true;
        }
        return latestRevisionCreatedAt == null
                || latestRevisionCreatedAt.isBefore(now.minus(AUTOSAVE_SNAPSHOT_INTERVAL));
    }
}
