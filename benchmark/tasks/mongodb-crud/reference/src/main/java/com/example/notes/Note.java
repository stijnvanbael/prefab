package com.example.notes;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.rest.RestEndpoint;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList
public record Note(
        @Id Reference<Note> id,
        @Version long version,
        @Filter @NotNull String title,
        @Nullable String text,
        @Filter(operator = Filter.Operator.EQUAL) boolean archived
) {
    @Create
    public Note(@NotNull String title, @Nullable String text) {
        this(Reference.create(), 0L, title, text, false);
    }

    @Update
    @RestEndpoint(operation = Update.class, path = "/archive", method = "POST")
    public Note archive() {
        return new Note(id, version, title, text, true);
    }

    @Delete
    public void delete() {
    }
}
