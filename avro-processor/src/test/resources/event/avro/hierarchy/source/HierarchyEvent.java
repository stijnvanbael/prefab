package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "hierarchy", format = AvroFormat.class)
public sealed interface HierarchyEvent permits HierarchyEvent.Created, HierarchyEvent.Updated {
    public record Created(
            String id,
            String name
    ) implements HierarchyEvent {
    }

    public record Updated(
            String id,
            String name
    ) implements HierarchyEvent {
    }
}