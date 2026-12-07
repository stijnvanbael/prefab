package be.appify.prefab.avro.format;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.messaging.EventRegistry;
import java.util.Map;
import java.util.Optional;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.junit.jupiter.api.Test;
import org.springframework.core.convert.support.DefaultConversionService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A transport that Prefab does not ship gets what every transport but Kafka gets: a bare Avro datum. */
class AvroFormatCustomTransportTest {
    record Order(String id, long amount) {
    }

    private static final Schema SCHEMA = new Schema.Parser().parse("""
            {"type":"record","name":"Order","namespace":"be.appify.prefab.avro.format",
             "fields":[{"name":"id","type":"string"},{"name":"amount","type":"long"}]}
            """);

    private final Wire wire = Wire.of(Wire.Transport.named("rabbitmq"), Map.of("host", "localhost"));
    private final DefaultConversionService conversion = new DefaultConversionService();
    private final AvroFormat format = new AvroFormat(conversion, new EventRegistry());

    AvroFormatCustomTransportTest() {
        conversion.addConverter(Order.class, GenericRecord.class, order -> {
            var record = new GenericData.Record(SCHEMA);
            record.put("id", order.id());
            record.put("amount", order.amount());
            return record;
        });
        conversion.addConverter(GenericRecord.class, Order.class,
                record -> new Order(record.get("id").toString(), (Long) record.get("amount")));
        format.registerReaderSchema(Order.class, SCHEMA);
    }

    @Test
    void roundTripsABareDatum() {
        format.prepare(wire);

        var encoded = format.encode(new SerializationFormat.EncodeContext("orders", new Order("a", 7), wire));
        var decoded = format.decode(new SerializationFormat.DecodeContext("orders", encoded.payload(), Map.of(),
                Optional.empty(), SerializationFormat.Target.of(Order.class), wire));

        assertThat(encoded.metadata()).isEmpty();
        assertThat(decoded).isEqualTo(new Order("a", 7));
    }

    @Test
    void namesTheTransportWhenKeysAreUnsupported() {
        var context = new SerializationFormat.EncodeKeyContext("orders", new Order("a", 7), wire);

        assertThatThrownBy(() -> format.encodeKey(context))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessage("Avro keys are only supported on Kafka, not on rabbitmq");
    }
}
