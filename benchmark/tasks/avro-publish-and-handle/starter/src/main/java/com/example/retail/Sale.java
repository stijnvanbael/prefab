package com.example.retail;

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
public record Sale(
        @Id Reference<Sale> id,
        @Version long version,
        @NotNull Reference<CashRegister> cashRegister,
        double amount,
        boolean paid
) {
    @Create
    public Sale(@NotNull Reference<CashRegister> cashRegister, double amount) {
        this(Reference.create(), 0L, cashRegister, amount, false);
    }

    @Update
    @RestEndpoint(operation = Update.class, path = "/pay", method = "POST")
    public Sale pay() {
        return new Sale(id, version, cashRegister, amount, true);
    }
}
