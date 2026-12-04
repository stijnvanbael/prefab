package event.avro;

import be.appify.prefab.core.annotations.Event;
import java.util.List;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "array-field", format = AvroFormat.class)
public record ArrayFieldEvent(
    List<String> tags,
    List<SaleLine> lines
) {
    public record SaleLine(
        String productId,
        int quantity
    ) {
    }
}