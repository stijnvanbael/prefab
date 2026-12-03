package com.example.library;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.service.Reference;
import java.math.BigDecimal;
import java.time.LocalDate;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
public record Book(
        @Id Reference<Book> id,
        @Version long version,
        @NotNull String title,
        @NotNull String author,
        int pages,
        String internalNote,
        String staffMemo,
        @NotNull BigDecimal price,
        @NotNull LocalDate publishedOn,
        @NotNull Status status
) {
    @Create
    public Book(
            @NotNull String title,
            @NotNull String author,
            int pages,
            String internalNote,
            String staffMemo,
            @NotNull BigDecimal price,
            @NotNull LocalDate publishedOn,
            @NotNull Status status
    ) {
        this(Reference.create(), 0L, title, author, pages, internalNote, staffMemo, price, publishedOn, status);
    }

    public enum Status {
        DRAFT,
        PUBLISHED
    }
}
