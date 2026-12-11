package com.zhixuan.studio.api.chapter.dto;

import com.zhixuan.studio.api.chapter.model.ChapterModels.CanonicalDocument;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ChapterDtos {

    private ChapterDtos() {
    }

    public record CreateChapterRequest(
            @NotBlank @Size(max = 200) String title,
            UUID afterChapterId,
            long baseTimelineRevision
    ) {
    }

    public record UpdateChapterRequest(long baseVersion, @NotBlank @Size(max = 200) String title) {
    }

    public record SaveChapterTextRequest(
            long baseVersion,
            @NotNull CanonicalDocument canonicalDoc,
            @NotBlank String saveReason,
            Instant clientSavedAt
    ) {
    }

    public record RevisionPinRequest(boolean pinned) {
    }

    public record RestoreRevisionRequest(boolean confirmed, long expectedVersion, Boolean pinned) {
    }

    public record ChapterDeletePreviewRequest(UUID chapterId, long baseTimelineRevision) {
    }

    public record ConfirmChapterDeleteRequest(boolean confirmed, @NotBlank String fingerprint) {
    }

    public record RestoreRecycleRequest(boolean confirmed, List<String> acknowledgedConflicts) {
    }
}
