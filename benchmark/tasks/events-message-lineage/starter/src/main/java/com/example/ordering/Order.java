package com.example.ordering;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.domain.EventPublisher;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.Size;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
public record Order(@Id Reference<Order> id, @Version long version, @Size(max = 255) String customer) {
    private static final EventPublisher<OrderPlaced> PLACED = EventPublisher.bind(OrderPlaced.class);

    @Create
    public Order(String customer) {
        this(Reference.create(), 0, customer);
        PLACED.publish(new OrderPlaced(id, customer));
    }
}
