package rest.asyncupdate;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.domain.EventPublisher;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;

@Aggregate
@AsyncCommit
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Order(
        @Id Reference<Order> id,
        String trackingCode,
        String status
) {
    private static final EventPublisher<OrderShipped> SHIPPED = EventPublisher.bind(OrderShipped.class);

    @be.appify.prefab.core.annotations.rest.RestEndpoint(
            operation = Update.class, path = "/ship", method = "POST")
    @Update
    public Order ship(@NotNull String trackingCode) {
        SHIPPED.publish(new OrderShipped(id, trackingCode));
        return this;
    }

    @Event(topic = "orders")
    public record OrderShipped(Reference<Order> id, String trackingCode) {
    }
}
