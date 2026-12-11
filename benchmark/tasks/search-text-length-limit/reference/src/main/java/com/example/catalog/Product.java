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
        @NotNull @Filter(operator = Filter.Operator.STARTS_WITH) String name,
        @NotNull @Filter String category,
        @NotNull BigDecimal price
) {
    @Create
    public Product(@NotNull String name, @NotNull String category, @NotNull BigDecimal price) {
        this(Reference.create(), 0L, name, category, price);
    }
}
