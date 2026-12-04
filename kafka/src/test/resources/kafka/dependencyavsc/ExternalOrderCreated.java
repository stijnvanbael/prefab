package kafka.dependencyavsc;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "prefab.external.order", platform = Event.Platform.KAFKA, format = AvroFormat.class)
@Avsc("kafka/dependencyavsc/ExternalOrderCreatedEvent.avsc")
public interface ExternalOrderCreated {
}

