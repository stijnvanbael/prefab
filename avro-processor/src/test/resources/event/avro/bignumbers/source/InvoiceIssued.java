package event.avro.bignumbers;

import be.appify.prefab.core.annotations.Decimal;
import be.appify.prefab.core.annotations.Event;
import java.math.BigDecimal;
import java.math.BigInteger;

@Event(topic = "invoice-issued", serialization = Event.Serialization.AVRO)
public record InvoiceIssued(
        @Decimal(precision = 12, scale = 2) BigDecimal amount,
        BigInteger counter,
        @Decimal(precision = 20, scale = 0) BigInteger bigCounter
) {
}
