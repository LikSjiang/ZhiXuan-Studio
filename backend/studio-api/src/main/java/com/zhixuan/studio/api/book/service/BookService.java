package com.zhixuan.studio.api.book.service;

import com.zhixuan.studio.api.book.model.BookDetail;
import com.zhixuan.studio.api.book.model.BookSummary;

import java.util.List;
import java.util.UUID;

public interface BookService {

    List<BookSummary> list(UUID workspaceId, boolean includeArchived, String cursor, int limit);

    BookDetail create(UUID workspaceId, String title, String description, UUID coverAttachmentId);

    BookDetail require(UUID workspaceId, UUID bookId);

    BookDetail update(UUID workspaceId, UUID bookId, String title, String description, UUID coverAttachmentId,
                      String status, long baseVersion);
}
