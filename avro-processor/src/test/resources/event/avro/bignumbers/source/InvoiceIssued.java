package event.avro.bignumbers;

import be.appify.prefab.core.annotations.Decimal;
import be.appify.prefab.core.annotations.Event;
import java.math.BigDecimal;
import java.math.BigInteger;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "invoice-issued", format = AvroFormat.class)
public record InvoiceIssued(
        @Decimal(precision = 12, scale = 2) BigDecimal amount,
        BigInteger counter,
        @Decimal(precision = 20, scale = 0) BigInteger bigCounter
) {
}
