package rest.asyncmultiplecreate;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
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
        String customerId,
        String status
) {
    private static final EventPublisher<OrderPlaced> PLACED = EventPublisher.bind(OrderPlaced.class);

    @Create
    public static void placeOrder(@NotNull String customerId) {
        PLACED.publish(new OrderPlaced(Reference.create(), customerId));
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = Create.class, path = "/quick")
    @Create
    public static void quickOrder(@NotNull String customerId, @NotNull String vipCode) {
        PLACED.publish(new OrderPlaced(Reference.create(), customerId + ":" + vipCode));
    }

    @Event(topic = "orders")
    public record OrderPlaced(Reference<Order> id, String customerId) {
    }
}
