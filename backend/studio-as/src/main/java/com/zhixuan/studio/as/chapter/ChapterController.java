package com.zhixuan.studio.as.chapter;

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
import com.zhixuan.studio.api.chapter.service.ChapterService;
import com.zhixuan.studio.as.auth.CurrentUsers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/books/{bookId}")
public class ChapterController {

    private final ChapterService chapters;

    public ChapterController(ChapterService chapters) {
        this.chapters = chapters;
    }

    @GetMapping("/chapters")
    public ChapterPage list(@PathVariable UUID bookId, @RequestParam(required = false) String cursor,
                            @RequestParam(defaultValue = "200") int limit,
                            @RequestParam(defaultValue = "false") boolean includeDeleted,
                            HttpServletRequest request) {
        return chapters.list(CurrentUsers.require(request).workspaceId(), bookId, cursor,
                Math.max(1, Math.min(limit, 500)), includeDeleted);
    }

    @PostMapping("/chapters")
    @ResponseStatus(HttpStatus.CREATED)
    public Chapter create(@PathVariable UUID bookId, @Valid @RequestBody CreateChapterRequest body,
                          HttpServletRequest request) {
        return chapters.create(CurrentUsers.require(request).workspaceId(), bookId, body);
    }

    @GetMapping("/chapters/{chapterId}")
    public Chapter get(@PathVariable UUID bookId, @PathVariable UUID chapterId, HttpServletRequest request) {
        return chapters.get(CurrentUsers.require(request).workspaceId(), bookId, chapterId);
    }

    @PatchMapping("/chapters/{chapterId}")
    public Chapter rename(@PathVariable UUID bookId, @PathVariable UUID chapterId,
                          @Valid @RequestBody UpdateChapterRequest body, HttpServletRequest request) {
        return chapters.rename(CurrentUsers.require(request).workspaceId(), bookId, chapterId, body);
    }

    @PostMapping("/chapters/{chapterId}/saves")
    public SaveResult save(@PathVariable UUID bookId, @PathVariable UUID chapterId,
                           @Valid @RequestBody SaveChapterTextRequest body, HttpServletRequest request) {
        return chapters.saveText(CurrentUsers.require(request).workspaceId(), bookId, chapterId, body);
    }

    @GetMapping("/chapters/{chapterId}/revisions")
    public RevisionPage revisions(@PathVariable UUID bookId, @PathVariable UUID chapterId,
                                  @RequestParam(required = false) String cursor,
                                  @RequestParam(defaultValue = "50") int limit,
                                  HttpServletRequest request) {
        return chapters.listRevisions(CurrentUsers.require(request).workspaceId(), bookId, chapterId, cursor,
                Math.max(1, Math.min(limit, 200)));
    }

    @GetMapping("/chapters/{chapterId}/revisions/{revisionId}")
    public DocumentRevisionDetail revision(@PathVariable UUID bookId, @PathVariable UUID chapterId,
                                           @PathVariable UUID revisionId, HttpServletRequest request) {
        return chapters.getRevision(CurrentUsers.require(request).workspaceId(), bookId, chapterId, revisionId);
    }

    @PatchMapping("/chapters/{chapterId}/revisions/{revisionId}")
    public DocumentRevision pin(@PathVariable UUID bookId, @PathVariable UUID chapterId,
                                @PathVariable UUID revisionId, @RequestBody RevisionPinRequest body,
                                HttpServletRequest request) {
        return chapters.pinRevision(CurrentUsers.require(request).workspaceId(), bookId, chapterId, revisionId, body);
    }

    @PostMapping("/chapters/{chapterId}/revisions/{revisionId}/restore")
    public RevisionRestoreResult restoreRevision(@PathVariable UUID bookId, @PathVariable UUID chapterId,
                                                 @PathVariable UUID revisionId, @RequestBody RestoreRevisionRequest body,
                                                 HttpServletRequest request) {
        return chapters.restoreRevision(CurrentUsers.require(request).workspaceId(), bookId, chapterId, revisionId, body);
    }

    @PostMapping("/chapter-delete-previews")
    public Preview previewDelete(@PathVariable UUID bookId, @RequestBody ChapterDeletePreviewRequest body,
                                 HttpServletRequest request) {
        return chapters.createDeletePreview(CurrentUsers.require(request).workspaceId(), bookId, body);
    }

    @PostMapping("/chapter-delete-previews/{previewId}/confirm")
    public RecycleEntry confirmDelete(@PathVariable UUID bookId, @PathVariable UUID previewId,
                                      @RequestBody ConfirmChapterDeleteRequest body, HttpServletRequest request) {
        return chapters.confirmDelete(CurrentUsers.require(request).workspaceId(), bookId, previewId, body);
    }

    @GetMapping("/recycle")
    public RecyclePage recycle(@PathVariable UUID bookId, @RequestParam(required = false) String cursor,
                               @RequestParam(defaultValue = "50") int limit,
                               @RequestParam(defaultValue = "false") boolean includeExpired,
                               HttpServletRequest request) {
        return chapters.listRecycle(CurrentUsers.require(request).workspaceId(), bookId, cursor,
                Math.max(1, Math.min(limit, 200)), includeExpired);
    }

    @PostMapping("/recycle/{entryId}/restore")
    public Chapter restoreRecycle(@PathVariable UUID bookId, @PathVariable UUID entryId,
                                  @RequestBody RestoreRecycleRequest body, HttpServletRequest request) {
        return chapters.restoreRecycle(CurrentUsers.require(request).workspaceId(), bookId, entryId, body);
    }
}
