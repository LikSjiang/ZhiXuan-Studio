package com.zhixuan.studio.api.book.service;

import com.zhixuan.studio.api.book.model.BookSummary;

import java.util.List;
import java.util.UUID;

public interface BookService {

    List<BookSummary> list(UUID workspaceId);

    BookSummary create(UUID workspaceId, String title);

    BookSummary require(UUID workspaceId, UUID bookId);
}
