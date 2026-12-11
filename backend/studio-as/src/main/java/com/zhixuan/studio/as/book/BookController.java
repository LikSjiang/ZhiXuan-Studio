package com.zhixuan.studio.as.book;

import com.zhixuan.studio.api.book.dto.BookDtos.BookListResponse;
import com.zhixuan.studio.api.book.dto.BookDtos.CreateBookRequest;
import com.zhixuan.studio.api.book.dto.BookDtos.UpdateBookRequest;
import com.zhixuan.studio.api.book.model.BookDetail;
import com.zhixuan.studio.api.book.service.BookService;
import com.zhixuan.studio.as.auth.CurrentUsers;
import com.zhixuan.studio.common.error.ApiException;
import com.zhixuan.studio.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/books")
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GetMapping
    public BookListResponse list(@RequestParam(defaultValue = "false") boolean includeArchived,
                                 @RequestParam(required = false) String cursor,
                                 @RequestParam(defaultValue = "50") int limit,
                                 HttpServletRequest request) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        var items = bookService.list(CurrentUsers.require(request).workspaceId(), includeArchived, cursor, safeLimit);
        String nextCursor = items.size() < safeLimit ? null
                : String.valueOf(parseCursor(cursor) + safeLimit);
        return new BookListResponse(items, nextCursor);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookDetail create(@Valid @RequestBody CreateBookRequest body, HttpServletRequest request) {
        return bookService.create(CurrentUsers.require(request).workspaceId(), body.title(), body.description(),
                body.coverAttachmentId());
    }

    @GetMapping("/{bookId}")
    public BookDetail get(@PathVariable UUID bookId, HttpServletRequest request) {
        return bookService.require(CurrentUsers.require(request).workspaceId(), bookId);
    }

    @PatchMapping("/{bookId}")
    public BookDetail update(@PathVariable UUID bookId, @Valid @RequestBody UpdateBookRequest body,
                             HttpServletRequest request) {
        return bookService.update(CurrentUsers.require(request).workspaceId(), bookId, body.title(), body.description(),
                body.coverAttachmentId(), body.status(), body.baseVersion());
    }

    private static int parseCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return 0;
        }
        try {
            int value = Integer.parseInt(cursor);
            if (value < 0) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Invalid cursor");
        }
    }
}
