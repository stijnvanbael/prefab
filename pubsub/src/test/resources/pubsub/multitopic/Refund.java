package pubsub.multitopic;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.domain.EventPublisher;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
public record Refund(
        @Id String id,
        @Version long version,
        @NotNull Double total,
        @NotNull LocalDate date
) {
    private static final EventPublisher<Created> CREATED = EventPublisher.bind(Created.class);

    @Create
    public Refund(@NotNull Double total) {
        this(java.util.UUID.randomUUID().toString(), 0L, total, LocalDate.now());
        CREATED.publish(new Created(id, total, date));
    }

    @Event(topic = "${topic.refund.name}", platform = Event.Platform.PUB_SUB)
    public record Created(String id, Double total, LocalDate date) {
    }
}