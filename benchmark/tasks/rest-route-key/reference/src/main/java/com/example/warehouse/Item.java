package com.example.warehouse;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.rest.RestEndpoint;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
public record Item(
        @Id Reference<Item> id,
        @Version long version,
        @NotNull String name,
        @NotNull String zone
) {
    @Create
    @RestEndpoint(path = "/{zone}")
    public Item(@NotNull String name, String zone) {
        this(Reference.create(), 0L, name, zone);
    }

    @Update
    @RestEndpoint(path = "/move/{zone}")
    public Item move(String zone) {
        return new Item(id, version, name, zone);
    }
}
