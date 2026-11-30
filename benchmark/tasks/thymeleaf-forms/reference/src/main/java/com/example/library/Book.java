package com.example.library;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.rest.Create;
import be.appify.prefab.core.annotations.rest.Delete;
import be.appify.prefab.core.annotations.rest.GetById;
import be.appify.prefab.core.annotations.rest.GetList;
import be.appify.prefab.core.annotations.rest.SortOrder;
import be.appify.prefab.core.annotations.rest.Update;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList(sorted = @SortOrder(property = "title"))
@Delete
public record Book(
        @Id Reference<Book> id,
        @Version long version,
        @NotBlank @Size(max = 80) String title,
        @NotBlank String author,
        @Min(1) int pages,
        boolean withdrawn,
        @Omit(writeOnly = true) String internalNote
) {
    @Create
    public Book(@NotBlank @Size(max = 80) String title, @NotBlank String author, @Min(1) int pages,
            String internalNote) {
        this(Reference.create(), 0L, title, author, pages, false, internalNote);
    }

    @Update
    public Book revise(@NotBlank @Size(max = 80) String title, @Min(1) int pages) {
        return new Book(id, version, title, author, pages, withdrawn, internalNote);
    }

    @Update(path = "/withdraw")
    public Book withdraw() {
        return new Book(id, version, title, author, pages, true, internalNote);
    }
}
