package com.example.library;

import static be.appify.prefab.core.annotations.rest.Filter.Operator.EQUAL;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.rest.Create;
import be.appify.prefab.core.annotations.rest.Filter;
import be.appify.prefab.core.annotations.rest.GetById;
import be.appify.prefab.core.annotations.rest.GetList;
import be.appify.prefab.core.annotations.rest.SortOrder;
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
