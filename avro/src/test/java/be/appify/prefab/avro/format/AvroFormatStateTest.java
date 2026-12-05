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

/** State stores carry no transport metadata: Avro reads a bare datum with the reader schema of the state type. */
class AvroFormatStateTest {
    record Total(String id, long total) {
    }

    private static final Schema SCHEMA = new Schema.Parser().parse("""
            {"type":"record","name":"Total","namespace":"be.appify.prefab.avro.format",
             "fields":[{"name":"id","type":"string"},{"name":"total","type":"long"}]}
            """);

    private final DefaultConversionService conversion = new DefaultConversionService();
    private final AvroFormat format = new AvroFormat(conversion, new EventRegistry());

    AvroFormatStateTest() {
        conversion.addConverter(Total.class, GenericRecord.class, total -> {
            var record = new GenericData.Record(SCHEMA);
            record.put("id", total.id());
            record.put("total", total.total());
            return record;
        });
        conversion.addConverter(GenericRecord.class, Total.class,
                record -> new Total(record.get("id").toString(), (Long) record.get("total")));
    }

    private SerializationFormat.DecodeContext context(byte[] payload) {
        return new SerializationFormat.DecodeContext("state", payload, Map.of(), Optional.empty(),
                SerializationFormat.Target.of(Total.class), Wire.state());
    }

    @Test
    void roundTripsStateOnTheStateWireWithTheReaderSchemaOfTheType() {
        format.registerReaderSchema(Total.class, SCHEMA);

        var encoded = format.encode(new SerializationFormat.EncodeContext("state", new Total("a", 7), Wire.state()));

        assertThat(format.decode(context(encoded.payload()))).isEqualTo(new Total("a", 7));
        assertThat(format.decodeTree(context(encoded.payload())).get("total").asLong()).isEqualTo(7);
    }

    @Test
    void failsClearlyWhenNoReaderSchemaIsRegistered() {
        var encoded = format.encode(new SerializationFormat.EncodeContext("state", new Total("a", 7), Wire.state()));

        assertThatThrownBy(() -> format.decode(context(encoded.payload())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no reader schema is registered");
    }
}
