package com.example.billing;

import be.appify.prefab.core.annotations.Aggregate;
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
        BigDecimal amount,
        BigInteger serial
) {
    @Create
    public Invoice(BigDecimal amount, BigInteger serial) {
        this(Reference.create(), 0L, amount, serial);
    }
}
