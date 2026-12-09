package com.zhixuan.studio.api.book.repository;

import com.zhixuan.studio.api.book.model.BookSummary;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookRepository {

    List<BookSummary> listByWorkspace(UUID workspaceId);

    BookSummary create(UUID workspaceId, String title);

    Optional<BookSummary> findByIdAndWorkspace(UUID workspaceId, UUID bookId);
}
