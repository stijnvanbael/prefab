package com.example.library;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Omit;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.SortOrder;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.rest.RestEndpoint;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById(security = @Security(role = "CATALOG_READER"))
@GetList(sorted = @SortOrder(property = "title"), security = @Security(role = "CATALOG_READER"))
@Delete(security = @Security(role = "LIBRARIAN"))
public record Book(
        @Id Reference<Book> id,
        @Version long version,
        @NotBlank @Size(max = 80) String title,
        @NotBlank String author,
        @Min(1) int pages,
        boolean withdrawn,
        @Omit(writeOnly = true) String internalNote
) {
    @Create(security = @Security(role = "LIBRARIAN"))
    public Book(
            @NotBlank @Size(max = 80) String title, @NotBlank String author, @Min(1) int pages,
            String internalNote
    ) {
        this(Reference.create(), 0L, title, author, pages, false, internalNote);
    }

    @Update(security = @Security(role = "LIBRARIAN"))
    public Book revise(@NotBlank @Size(max = 80) String title, @Min(1) int pages) {
        return new Book(id, version, title, author, pages, withdrawn, internalNote);
    }

    @Update(security = @Security(role = "LIBRARIAN"))
    @RestEndpoint(operation = Update.class, path = "/withdraw")
    public Book withdraw() {
        return new Book(id, version, title, author, pages, true, internalNote);
    }
}
