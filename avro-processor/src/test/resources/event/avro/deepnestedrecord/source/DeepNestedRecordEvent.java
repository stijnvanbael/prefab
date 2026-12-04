package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "deep-nested-record", format = AvroFormat.class)
public record DeepNestedRecordEvent(
        String id,
        Order order) {
    public record Order(
            String orderId,
            Address shippingAddress
    ) {
        public record Address(
                String street,
                String city
        ) {
        }
    }
}

