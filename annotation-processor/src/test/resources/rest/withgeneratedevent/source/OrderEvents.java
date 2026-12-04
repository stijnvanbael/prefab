package rest.withgeneratedevent;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "order-created", format = AvroFormat.class)
@Avsc("rest/withgeneratedevent/source/OrderCreatedEvent.avsc")
public interface OrderEvents {
}

