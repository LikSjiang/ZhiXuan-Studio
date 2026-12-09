package com.zhixuan.studio.core.book;

import com.zhixuan.studio.api.book.model.BookSummary;
import com.zhixuan.studio.api.book.repository.BookRepository;
import com.zhixuan.studio.api.book.service.BookService;
import com.zhixuan.studio.common.error.ApiException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class BookServiceImpl implements BookService {

    private final BookRepository books;

    public BookServiceImpl(BookRepository books) {
        this.books = books;
    }

    @Override
    public List<BookSummary> list(UUID workspaceId) {
        return books.listByWorkspace(workspaceId);
    }

    @Override
    public BookSummary create(UUID workspaceId, String title) {
        return books.create(workspaceId, title.trim());
    }

    @Override
    public BookSummary require(UUID workspaceId, UUID bookId) {
        return books.findByIdAndWorkspace(workspaceId, bookId).orElseThrow(ApiException::notFound);
    }
}
