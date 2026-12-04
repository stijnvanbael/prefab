package com.example.library;

import static be.appify.prefab.core.annotations.operation.Filter.Operator.EQUAL;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList(sorted = @SortOrder(property = "title"))
public record Book(
        @Id Reference<Book> id,
        @Version long version,
        @NotNull String title,
        @NotNull @Filter(operator = EQUAL) String author,
        int pages,
        @Omit(writeOnly = true) String internalNote
) {
    @Create
    public Book(@NotNull String title, @NotNull String author, int pages, String internalNote) {
        this(Reference.create(), 0L, title, author, pages, internalNote);
    }
}
