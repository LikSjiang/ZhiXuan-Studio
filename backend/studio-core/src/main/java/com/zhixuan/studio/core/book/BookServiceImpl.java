package com.zhixuan.studio.core.book;

import com.zhixuan.studio.api.book.model.BookDetail;
import com.zhixuan.studio.api.book.model.BookSummary;
import com.zhixuan.studio.api.book.repository.BookRepository;
import com.zhixuan.studio.api.book.service.BookService;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import com.zhixuan.studio.core.sync.SyncChangeWriter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class BookServiceImpl implements BookService {

    private final BookRepository books;
    private final SyncChangeWriter changes;

    public BookServiceImpl(BookRepository books, SyncChangeWriter changes) {
        this.books = books;
        this.changes = changes;
    }

    @Override
    public List<BookSummary> list(UUID workspaceId, boolean includeArchived, String cursor, int limit) {
        return books.listByWorkspace(workspaceId, includeArchived, cursor, limit);
    }

    @Override
    @Transactional
    public BookDetail create(UUID workspaceId, String title, String description, UUID coverAttachmentId) {
        if (coverAttachmentId != null) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.VALIDATION_ERROR,
                    "Cover attachments are not supported in this stage");
        }
        BookSummary created = books.create(workspaceId, title.trim(), description, null);
        BookDetail detail = require(workspaceId, created.id());
        changes.append(workspaceId, detail.id(), "book", detail.id(), "upsert", detail.version(), detail);
        return detail;
    }

    @Override
    public BookDetail require(UUID workspaceId, UUID bookId) {
        return books.findDetailByIdAndWorkspace(workspaceId, bookId).orElseThrow(ApiException::notFound);
    }

    @Override
    @Transactional
    public BookDetail update(UUID workspaceId, UUID bookId, String title, String description, UUID coverAttachmentId,
                             String status, long baseVersion) {
        if (coverAttachmentId != null) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.VALIDATION_ERROR,
                    "Cover attachments are not supported in this stage");
        }
        BookDetail updated = books.update(workspaceId, bookId, title, description, null, status, baseVersion);
        changes.append(workspaceId, updated.id(), "book", updated.id(), "upsert", updated.version(), updated);
        return updated;
    }
}
