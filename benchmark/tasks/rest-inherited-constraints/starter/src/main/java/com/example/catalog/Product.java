package com.example.catalog;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.service.Reference;
import java.math.BigDecimal;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
public record Product(
        @Id Reference<Product> id,
        @Version long version,
        String name,
        BigDecimal price
) {
    @Create
    public Product(String name, BigDecimal price) {
        this(Reference.create(), 0L, name, price);
    }

    @Update
    public Product change(String name, BigDecimal price) {
        return new Product(id, version, name, price);
    }
}
