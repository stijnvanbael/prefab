package com.example.support;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Delete;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@Delete
public record Ticket(
        @Id Reference<Ticket> id,
        @Version long version,
        @NotNull String title,
        @NotNull String priority
) {
    @Create
    public Ticket(@NotNull String title) {
        this(Reference.create(), 0L, title, "NORMAL");
    }
}
