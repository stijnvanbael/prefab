package com.example.library;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.DisplayField;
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
@DisplayField("title")
@GetById
@GetList(sorted = @SortOrder(property = "title"))
public record Book(
        @Id Reference<Book> id,
        @Version long version,
        @NotNull @Filter(operator = Filter.Operator.FULL_TEXT, parameter = "query") String title,
        @NotNull @Filter(operator = Filter.Operator.FULL_TEXT, parameter = "query") String author,
        int pages
) {
    @Create
    public Book(@NotNull String title, @NotNull String author, int pages) {
        this(Reference.create(), 0L, title, author, pages);
    }
}
