package com.example.support;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.CreateOrUpdate;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.rest.RestEndpoint;
import org.springframework.data.annotation.Id;

@Aggregate(plural = "ticket-imports")
public record TicketImport(@Id String id, String title) {
    @Create
    @CreateOrUpdate(update = "rename", lookupKey = "id")
    @RestEndpoint(operation = Create.class, method = "PUT", path = "/{id}")
    public TicketImport {}

    @Update(frontends = Frontend.MCP)
    public TicketImport rename(String title) {
        return new TicketImport(id, title);
    }
}
