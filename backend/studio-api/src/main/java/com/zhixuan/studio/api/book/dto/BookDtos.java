package com.zhixuan.studio.api.book.dto;

import com.zhixuan.studio.api.book.model.BookSummary;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class BookDtos {

    private BookDtos() {
    }

    public record BookListResponse(List<BookSummary> items) {
    }

    public record CreateBookRequest(@NotBlank @Size(max = 200) String title) {
    }
}
