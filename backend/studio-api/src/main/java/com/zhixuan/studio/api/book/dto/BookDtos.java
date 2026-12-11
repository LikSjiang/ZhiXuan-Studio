package com.zhixuan.studio.api.book.dto;

import com.zhixuan.studio.api.book.model.BookSummary;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class BookDtos {

    private BookDtos() {
    }

    public record BookListResponse(List<BookSummary> items, String nextCursor) {
    }

    public record CreateBookRequest(
            @NotBlank @Size(max = 200) String title,
            @Size(max = 5000) String description,
            UUID coverAttachmentId
    ) {
    }

    public record UpdateBookRequest(
            long baseVersion,
            @Size(min = 1, max = 200) String title,
            @Size(max = 5000) String description,
            UUID coverAttachmentId,
            String status
    ) {
    }
}
