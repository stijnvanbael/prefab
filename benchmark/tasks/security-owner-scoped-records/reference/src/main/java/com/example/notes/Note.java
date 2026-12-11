package com.example.notes;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Owner;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList
public record Note(
        @Id Reference<Note> id,
        @Version long version,
        @Owner(bypassAuthorities = "ROLE_ADMIN") String owner,
        @NotNull @Filter String title,
        String text
) {
    @Create
    public Note(@NotNull String title, String text) {
        this(Reference.create(), 0L, null, title, text);
    }

    @Update
    public Note update(@NotNull String title, String text) {
        return new Note(id, version, owner, title, text);
    }

    @Delete
    public void delete() {
    }
}
