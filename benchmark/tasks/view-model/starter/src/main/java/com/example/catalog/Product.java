package com.example.catalog;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.GetList;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
@GetList
public record Product(
        @Id Reference<Product> id,
        @Version long version,
        @NotNull String name,
        @Filter(operator = Filter.Operator.EQUAL) @NotNull String category,
        @NotNull BigDecimal price,
        int stock,
        @NotNull String supplierNotes
) {
    @Create
    public Product(@NotNull String name, @NotNull String category, @NotNull BigDecimal price, int stock,
            @NotNull String supplierNotes) {
        this(Reference.create(), 0L, name, category, price, stock, supplierNotes);
    }
}
