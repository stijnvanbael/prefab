package event.serialization.nested.sale;

import be.appify.prefab.core.annotations.Aggregate;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.core.annotations.PartitioningKey;
import be.appify.prefab.core.annotations.operation.Create;
import be.appify.prefab.core.domain.EventPublisher;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.dbmigration.DbMigrationPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

@Aggregate
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
@Generate(plugin = DbMigrationPlugin.class, enabled = false)
public record Sale(
        @Id Reference<Sale> id,
        @Version long version
) {
    private static final EventPublisher<Created> CREATED = EventPublisher.bind(Created.class);

    @Create
    public Sale() {
        this(Reference.create(), 0L);
        CREATED.publish(new Created(id));
    }

    @Event(topic = "sale")
    public sealed interface Events permits Created {
        @PartitioningKey
        Reference<Sale> id();
    }

    public record Created(Reference<Sale> id) implements Events {
    }
}
