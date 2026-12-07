package com.example.warehouse;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
public record Item(
        @Id Reference<Item> id,
        @Version long version,
        @NotNull String name
) {
    @Create
    public Item(@NotNull String name) {
        this(Reference.create(), 0L, name);
    }
}
