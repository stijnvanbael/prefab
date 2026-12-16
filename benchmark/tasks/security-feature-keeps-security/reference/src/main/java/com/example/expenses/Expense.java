package com.example.expenses;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.annotations.operation.Security;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.rest.RestEndpoint;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList
public record Expense(
        @Id Reference<Expense> id,
        @Version long version,
        @NotNull String description,
        @NotNull BigDecimal amount,
        @NotNull ExpenseStatus status
) {
    @Create
    public Expense(@NotNull String description, @NotNull BigDecimal amount) {
        this(Reference.create(), 0L, description, amount, ExpenseStatus.SUBMITTED);
    }

    @Update(security = @Security(role = "MANAGER"))
    @RestEndpoint(method = "POST", path = "/approve")
    public Expense approve() {
        return new Expense(id, version, description, amount, ExpenseStatus.APPROVED);
    }
}
