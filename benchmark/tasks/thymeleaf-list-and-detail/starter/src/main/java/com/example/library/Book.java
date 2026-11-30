package com.example.library;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.rest.Create;
import be.appify.prefab.core.service.Reference;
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
        String internalNote
) {
    @Create
    public Book(@NotNull String title, @NotNull String author, int pages, String internalNote) {
        this(Reference.create(), 0L, title, author, pages, internalNote);
    }
}
