package eventsonly;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Event;

@Event(topic = "catalog", format = AvroFormat.class)
public sealed interface CatalogEvent permits CatalogEvent.Added, CatalogEvent.Removed {
    record Added(String id, String description) implements CatalogEvent {
    }

    record Removed(String id, String reason) implements CatalogEvent {
    }
}
