package com.zhixuan.studio.api.outline.model;

import java.util.List;
import java.util.UUID;

public record OutlineNode(
        UUID id,
        UUID bookId,
        UUID parentId,
        String type,
        String title,
        String content,
        String status,
        List<String> pacingTags,
        UUID chapterId,
        long version,
        List<OutlineNode> children
) {
}
