package com.zhixuan.studio.api.outline.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class OutlineDtos {

    private OutlineDtos() {
    }

    public record CreateOutlineNodeRequest(
            @NotBlank String type,
            @NotBlank @Size(max = 200) String title,
            UUID parentId,
            long baseVersion,
            String status,
            List<@Size(max = 32) String> pacingTags
    ) {
    }

    public record UpdateOutlineNodeRequest(
            long baseVersion,
            @Size(min = 1, max = 200) String title,
            @Size(max = 100000) String content,
            UUID parentId,
            String status,
            List<@Size(max = 32) String> pacingTags,
            UUID chapterId
    ) {
    }

    public record OutlineTree(List<OutlineNodeResponse> roots, long bookVersion) {
    }

    public record OutlineNodeResponse(
            UUID id,
            UUID bookId,
            String type,
            String title,
            String content,
            String status,
            List<String> pacingTags,
            UUID chapterId,
            long version,
            List<OutlineNodeResponse> children
    ) {
    }
}
