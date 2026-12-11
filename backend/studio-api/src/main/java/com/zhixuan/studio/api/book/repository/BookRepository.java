package com.zhixuan.studio.api.book.repository;

import com.zhixuan.studio.api.book.model.BookDetail;
import com.zhixuan.studio.api.book.model.BookSummary;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookRepository {

    List<BookSummary> listByWorkspace(UUID workspaceId, boolean includeArchived, String cursor, int limit);

    BookSummary create(UUID workspaceId, String title, String description, UUID coverAttachmentId);

    Optional<BookSummary> findByIdAndWorkspace(UUID workspaceId, UUID bookId);

    Optional<BookDetail> findDetailByIdAndWorkspace(UUID workspaceId, UUID bookId);

    BookDetail update(UUID workspaceId, UUID bookId, String title, String description, UUID coverAttachmentId,
                      String status, long baseVersion);
}
