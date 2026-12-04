package com.example.library;

import static be.appify.prefab.core.annotations.operation.Filter.Operator.EQUAL;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.DisplayField;
import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.ScreenField;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@DisplayField("title")
@GetById
@GetList(sorted = @SortOrder(property = "title"))
public record Book(
        @Id Reference<Book> id,
        @Version long version,
        @NotNull String title,
        @NotNull @Filter(operator = EQUAL) String author,
        int pages,
        @Omit(writeOnly = true) String internalNote,
        @ScreenField(hidden = true) String staffMemo,
        @ScreenField(order = 0) @NotNull BigDecimal price,
        @NotNull LocalDate publishedOn,
        @NotNull Status status
) {
    @Create
    public Book(
            @NotNull @Doc("The title shown in the catalogue") String title,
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
