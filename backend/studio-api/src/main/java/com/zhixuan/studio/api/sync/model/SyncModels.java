package com.zhixuan.studio.api.sync.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SyncModels {

    private SyncModels() {
    }

    public record SyncChange(String objectType, UUID objectId, String changeType, long version, Object payload,
                             Instant serverTime) {
    }

    public record PullResponse(List<SyncChange> changes, String nextCursor, boolean hasMore) {
    }

    public record SyncOperation(UUID mutationId, String objectType, UUID objectId, String operation, Long baseVersion,
                                Object payload, Integer localSequence) {
    }

    public record Applied(UUID mutationId, UUID objectId, long version) {
    }

    public record Conflicted(UUID mutationId, UUID objectId, String conflictKind, Long serverVersion, UUID conflictId) {
    }

    public record Retryable(UUID mutationId, String reason) {
    }

    public record Rejected(UUID mutationId, String code, String message) {
    }

    public record PushReceipt(List<Applied> applied, List<Conflicted> conflicted, List<Retryable> retryable,
                              List<Rejected> rejected, String nextCursor) {
    }

    public record OfflineItem(String kind, UUID objectId, long version, long sizeBytes, String checksum,
                              String downloadPath) {
    }

    public record OfflineOmission(String kind, String reason) {
    }

    public record OfflineManifest(UUID bookId, String manifestVersion, long timelineRevision, Instant generatedAt,
                                  long totalBytes, List<OfflineItem> items, List<OfflineOmission> omissions) {
    }
}
