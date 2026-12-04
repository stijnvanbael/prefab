package rest.asyncmethodlevel;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.Update;
import be.appify.prefab.core.domain.EventPublisher;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;

@Aggregate
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Order(
        @Id Reference<Order> id,
        String customerId,
        String status
) {
    private static final EventPublisher<OrderPlaced> PLACED = EventPublisher.bind(OrderPlaced.class);
    private static final EventPublisher<OrderCancelled> CANCELLED = EventPublisher.bind(OrderCancelled.class);

    @Create
    @AsyncCommit
    public static void placeOrder(@NotNull String customerId) {
        PLACED.publish(new OrderPlaced(Reference.create(), customerId));
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = Update.class, path = "/cancel")
    @Update
    @AsyncCommit
    public Order cancel() {
        CANCELLED.publish(new OrderCancelled(id));
        return this;
    }

    @Event(topic = "orders")
    public record OrderPlaced(Reference<Order> id, String customerId) {
    }

    @Event(topic = "orders")
    public record OrderCancelled(Reference<Order> id) {
    }
}
