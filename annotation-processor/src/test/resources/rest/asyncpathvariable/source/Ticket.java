package rest.asyncpathvariable;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.AsyncCommit;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.annotations.operation.ServiceKey;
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
public record Ticket(
        @Id Reference<Ticket> id,
        String queue,
        String subject,
        String status
) {
    private static final EventPublisher<TicketOpened> OPENED = EventPublisher.bind(TicketOpened.class);
    private static final EventPublisher<TicketTransitioned> TRANSITIONED =
            EventPublisher.bind(TicketTransitioned.class);

    @be.appify.prefab.core.annotations.rest.RestEndpoint(operation = Create.class, path = "/{queue}")
    @Create
    public static void open(@ServiceKey String queue, @NotNull String subject) {
        OPENED.publish(new TicketOpened(Reference.create(), queue, subject));
    }

    @be.appify.prefab.core.annotations.rest.RestEndpoint(
            operation = Update.class, path = "/{status}/transition")
    @Update
    public Ticket transition(@ServiceKey String status) {
        TRANSITIONED.publish(new TicketTransitioned(id, status));
        return new Ticket(id, queue, subject, status);
    }

    @Event(topic = "tickets")
    public record TicketOpened(Reference<Ticket> id, String queue, String subject) {
    }

    @Event(topic = "tickets")
    public record TicketTransitioned(Reference<Ticket> id, String status) {
    }
}
