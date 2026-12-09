package com.zhixuan.studio.book;

import com.zhixuan.studio.auth.AuthFilter;
import com.zhixuan.studio.auth.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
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
        AuthenticatedUser user = AuthFilter.currentUser(request);
        return new BookListResponse(bookService.list(user.workspaceId()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookSummary create(@Valid @RequestBody CreateBookRequest body, HttpServletRequest request) {
        return bookService.create(AuthFilter.currentUser(request).workspaceId(), body.title());
    }

    @GetMapping("/{bookId}")
    public BookSummary get(@PathVariable UUID bookId, HttpServletRequest request) {
        return bookService.require(AuthFilter.currentUser(request).workspaceId(), bookId);
    }

    public record BookListResponse(List<BookSummary> items) {
    }

        public record CreateBookRequest(@NotBlank @Size(max = 200) String title) {
    }
}
