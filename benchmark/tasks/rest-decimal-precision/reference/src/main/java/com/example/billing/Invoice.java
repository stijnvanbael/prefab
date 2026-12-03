package com.example.billing;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Decimal;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.service.Reference;
import java.math.BigDecimal;
import java.math.BigInteger;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
public record Invoice(
        @Id Reference<Invoice> id,
        @Version long version,
        @Decimal(precision = 12, scale = 2) BigDecimal amount,
        @Decimal(precision = 20, scale = 0) BigInteger serial
) {
    @Create
    public Invoice(
            @Decimal(precision = 12, scale = 2) BigDecimal amount,
            @Decimal(precision = 20, scale = 0) BigInteger serial
    ) {
        this(Reference.create(), 0L, amount, serial);
    }
}
