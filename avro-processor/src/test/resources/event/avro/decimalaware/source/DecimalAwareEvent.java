package event.avro.decimalaware;

import be.appify.prefab.core.annotations.Event;
import java.math.BigDecimal;
import java.util.List;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "decimal-aware", format = AvroFormat.class)
public record DecimalAwareEvent(
        BigDecimal amount,
        BigDecimal optionalAmount,
        List<BigDecimal> amounts) {
}
