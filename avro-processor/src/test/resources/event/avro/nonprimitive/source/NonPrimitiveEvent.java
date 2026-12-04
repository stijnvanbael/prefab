package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.service.Reference;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "non-primitive", format = AvroFormat.class)
public record NonPrimitiveEvent(
        Status status,
        Instant timestamp,
        LocalDate date,
        Duration duration,
        BigDecimal amount,
        Reference<Object> reference
) {
    public enum Status {
        ACTIVE,
        INACTIVE,
        PENDING
    }
}