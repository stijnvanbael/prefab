package com.example.shipping;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.GetById;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.annotations.rest.RestEndpoint;
import be.appify.prefab.core.domain.EventPublisher;
import be.appify.prefab.core.service.Reference;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@GetById
public record Shipment(
        @Id Reference<Shipment> id,
        @Version long version,
        @NotNull String recipient,
        @Nullable String carrier,
        @Nullable String trackingNumber
) {
    private static final EventPublisher<ShipmentDispatched> DISPATCHED = EventPublisher.bind(ShipmentDispatched.class);

    @Create
    public Shipment(@NotNull String recipient) {
        this(Reference.create(), 0L, recipient, null, null);
    }

    @Update
    @RestEndpoint(operation = Update.class, path = "/dispatch", method = "POST")
    public Shipment dispatch(@NotNull String carrier, @NotNull String trackingNumber) {
        DISPATCHED.publish(new ShipmentDispatched(id.id(), carrier, trackingNumber));
        return new Shipment(id, version, recipient, carrier, trackingNumber);
    }
}
