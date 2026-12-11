package com.zhixuan.studio.api.chapter.repository;

import com.zhixuan.studio.api.chapter.model.ChapterModels.Chapter;
import com.zhixuan.studio.api.chapter.model.ChapterModels.ChapterSummary;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Preview;
import com.zhixuan.studio.api.chapter.model.ChapterModels.RecycleEntry;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChapterRepository {

    List<ChapterSummary> list(UUID workspaceId, UUID bookId, Long cursor, int limit, boolean includeDeleted);

    Optional<Chapter> find(UUID workspaceId, UUID bookId, UUID chapterId);

    Chapter create(UUID workspaceId, UUID bookId, String title, UUID afterChapterId, long baseTimelineRevision);

    Chapter rename(UUID workspaceId, UUID bookId, UUID chapterId, String title, long baseVersion);

    void softDelete(UUID workspaceId, UUID bookId, UUID chapterId);

    void restore(UUID workspaceId, UUID bookId, UUID chapterId, boolean reassignPosition);

    long timelineRevision(UUID workspaceId, UUID bookId);

    void incrementTimelineRevision(UUID workspaceId, UUID bookId);

    RecycleEntry insertRecycle(UUID workspaceId, UUID bookId, UUID chapterId, Instant purgeAt);

    void markRecycleRestored(UUID workspaceId, UUID bookId, UUID entryId);

    Optional<RecycleEntry> findRecycle(UUID workspaceId, UUID bookId, UUID entryId);

    List<RecycleEntry> listRecycle(UUID workspaceId, UUID bookId, Long cursor, int limit, boolean includeExpired);

    Preview createDeletePreview(UUID workspaceId, UUID bookId, UUID chapterId, long baseTimelineRevision,
                                Instant expiresAt);

    Preview requireDeletePreview(UUID workspaceId, UUID bookId, UUID previewId);

}
