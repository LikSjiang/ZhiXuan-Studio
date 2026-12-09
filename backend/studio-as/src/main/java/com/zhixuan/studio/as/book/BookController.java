package com.zhixuan.studio.as.book;

import com.zhixuan.studio.api.book.dto.BookDtos.BookListResponse;
import com.zhixuan.studio.api.book.dto.BookDtos.CreateBookRequest;
import com.zhixuan.studio.api.book.model.BookSummary;
import com.zhixuan.studio.api.book.service.BookService;
import com.zhixuan.studio.as.auth.CurrentUsers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
    public BookListResponse list(HttpServletRequest request) {
        return new BookListResponse(bookService.list(CurrentUsers.require(request).workspaceId()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookSummary create(@Valid @RequestBody CreateBookRequest body, HttpServletRequest request) {
        return bookService.create(CurrentUsers.require(request).workspaceId(), body.title());
    }

    @GetMapping("/{bookId}")
    public BookSummary get(@PathVariable UUID bookId, HttpServletRequest request) {
        return bookService.require(CurrentUsers.require(request).workspaceId(), bookId);
    }
}
