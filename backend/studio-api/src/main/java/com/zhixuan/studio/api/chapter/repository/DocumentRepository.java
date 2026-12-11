package com.zhixuan.studio.api.chapter.repository;

import com.zhixuan.studio.api.chapter.model.ChapterModels.CanonicalDocument;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentContent;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentRevision;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentRevisionDetail;
import com.zhixuan.studio.api.chapter.model.ChapterModels.SaveResult;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository {

    Optional<DocumentContent> findByChapter(UUID workspaceId, UUID bookId, UUID chapterId);

    SaveResult save(UUID workspaceId, UUID bookId, UUID chapterId, long baseVersion, CanonicalDocument document,
                    String saveReason, boolean createRevision);

    List<DocumentRevision> listRevisions(UUID workspaceId, UUID bookId, UUID chapterId, Long cursor, int limit);

    Optional<DocumentRevisionDetail> findRevision(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId);

    DocumentRevision updatePin(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId, boolean pinned);

    SaveResult restoreRevision(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId, long expectedVersion,
                               boolean pinned);

    Optional<DocumentRevision> latestRevision(UUID workspaceId, UUID bookId, UUID chapterId);
}
