package com.zhixuan.studio.api.chapter.service;

import com.zhixuan.studio.api.chapter.dto.ChapterDtos.ChapterDeletePreviewRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.ConfirmChapterDeleteRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.CreateChapterRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.RestoreRecycleRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.RestoreRevisionRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.RevisionPinRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.SaveChapterTextRequest;
import com.zhixuan.studio.api.chapter.dto.ChapterDtos.UpdateChapterRequest;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Chapter;
import com.zhixuan.studio.api.chapter.model.ChapterModels.ChapterPage;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentRevision;
import com.zhixuan.studio.api.chapter.model.ChapterModels.DocumentRevisionDetail;
import com.zhixuan.studio.api.chapter.model.ChapterModels.Preview;
import com.zhixuan.studio.api.chapter.model.ChapterModels.RecycleEntry;
import com.zhixuan.studio.api.chapter.model.ChapterModels.RecyclePage;
import com.zhixuan.studio.api.chapter.model.ChapterModels.RevisionPage;
import com.zhixuan.studio.api.chapter.model.ChapterModels.RevisionRestoreResult;
import com.zhixuan.studio.api.chapter.model.ChapterModels.SaveResult;

import java.util.UUID;

public interface ChapterService {

    ChapterPage list(UUID workspaceId, UUID bookId, String cursor, int limit, boolean includeDeleted);

    Chapter create(UUID workspaceId, UUID bookId, CreateChapterRequest request);

    Chapter get(UUID workspaceId, UUID bookId, UUID chapterId);

    Chapter rename(UUID workspaceId, UUID bookId, UUID chapterId, UpdateChapterRequest request);

    SaveResult saveText(UUID workspaceId, UUID bookId, UUID chapterId, SaveChapterTextRequest request);

    RevisionPage listRevisions(UUID workspaceId, UUID bookId, UUID chapterId, String cursor, int limit);

    DocumentRevisionDetail getRevision(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId);

    DocumentRevision pinRevision(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId, RevisionPinRequest request);

    RevisionRestoreResult restoreRevision(UUID workspaceId, UUID bookId, UUID chapterId, UUID revisionId,
                                          RestoreRevisionRequest request);

    Preview createDeletePreview(UUID workspaceId, UUID bookId, ChapterDeletePreviewRequest request);

    RecycleEntry confirmDelete(UUID workspaceId, UUID bookId, UUID previewId, ConfirmChapterDeleteRequest request);

    RecyclePage listRecycle(UUID workspaceId, UUID bookId, String cursor, int limit, boolean includeExpired);

    Chapter restoreRecycle(UUID workspaceId, UUID bookId, UUID entryId, RestoreRecycleRequest request);
}
