package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "nested-record", format = AvroFormat.class)
public record NestedRecordEvent(
        String id,
        Money totalAmount,
        Money paidAmount
) {
    public record Money(
            String currency,
            double amount
    ) {
    }
}
