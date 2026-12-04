package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Transient;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "transient-field", format = AvroFormat.class)
public record TransientFieldEvent(
        String id,
        @Transient String previewToken,
        Details details
) {
    public record Details(
            String sku,
            @Transient String cacheKey
    ) {
    }
}
