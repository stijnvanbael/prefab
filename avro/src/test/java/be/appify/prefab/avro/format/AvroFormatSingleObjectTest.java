package be.appify.prefab.avro.format;

import be.appify.prefab.core.format.SerializationFormat;
import be.appify.prefab.core.format.SerializationFormat.DecodeContext;
import be.appify.prefab.core.format.SerializationFormat.EncodeContext;
import be.appify.prefab.core.format.SerializationFormat.Target;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.messaging.EventRegistry;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.apache.avro.Schema;
import org.apache.avro.SchemaNormalization;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericDatumWriter;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.io.EncoderFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.convert.support.DefaultConversionService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** On Pub/Sub and SNS/SQS an Avro payload is a single-object message that names its writer schema. */
class AvroFormatSingleObjectTest {
    record Order(String id, long amount, String currency) {
    }

    private static final Schema CURRENT = new Schema.Parser().parse("""
            {"type":"record","name":"AvroFormatSingleObjectTest_Order","namespace":"be.appify.prefab.avro.format",
             "fields":[{"name":"id","type":"string"},{"name":"amount","type":"long"},
                       {"name":"currency","type":"string","default":"EUR"}]}
            """);
    private static final Schema BEFORE_CURRENCY = new Schema.Parser().parse("""
            {"type":"record","name":"AvroFormatSingleObjectTest_Order","namespace":"be.appify.prefab.avro.format",
             "fields":[{"name":"id","type":"string"},{"name":"amount","type":"long"}]}
            """);
    private static final Schema INT_AMOUNT = new Schema.Parser().parse("""
            {"type":"record","name":"AvroFormatSingleObjectTest_Order","namespace":"be.appify.prefab.avro.format",
             "fields":[{"name":"id","type":"string"},{"name":"amount","type":"int"},
                       {"name":"currency","type":"string"}]}
            """);
    private static final Schema RENAMED_FIELD = new Schema.Parser().parse("""
            {"type":"record","name":"AvroFormatSingleObjectTest_Order","namespace":"be.appify.prefab.avro.format",
             "fields":[{"name":"id","type":"string"},{"name":"total","type":"long"},
                       {"name":"currency","type":"string"}]}
            """);
    private static final Schema ALIASED = new Schema.Parser().parse("""
            {"type":"record","name":"AvroFormatSingleObjectTest_Order","namespace":"be.appify.prefab.avro.format",
             "fields":[{"name":"id","type":"string"},{"name":"amount","aliases":["total"],"type":"long"},
                       {"name":"currency","type":"string","default":"EUR"}]}
            """);

    private final DefaultConversionService conversion = new DefaultConversionService();
    private final AvroFormat format = new AvroFormat(conversion, new EventRegistry());

    AvroFormatSingleObjectTest() {
        conversion.addConverter(Order.class, GenericRecord.class, order -> {
            var record = new GenericData.Record(CURRENT);
            record.put("id", order.id());
            record.put("amount", order.amount());
            record.put("currency", order.currency());
            return record;
        });
        conversion.addConverter(GenericRecord.class, Order.class, record -> new Order(
                record.get("id").toString(), ((Number) record.get("amount")).longValue(),
                record.get("currency").toString()));
    }

    static Stream<Wire> wires() {
        return Stream.of(Wire.pubSub(), Wire.snsSqs());
    }

    @ParameterizedTest
    @MethodSource("wires")
    void roundTripsASingleObjectMessage(Wire wire) {
        format.registerReaderSchema(Order.class, CURRENT);

        var encoded = format.encode(new EncodeContext("orders", new Order("a", 7, "USD"), wire));

        assertThat(decode(encoded.payload(), encoded.metadata(), wire)).isEqualTo(new Order("a", 7, "USD"));
    }

    @Test
    void writesMarkerAndFingerprintOfTheWriterSchema() {
        format.registerReaderSchema(Order.class, CURRENT);

        var encoded = format.encode(new EncodeContext("orders", new Order("a", 7, "USD"), Wire.pubSub()));

        var header = ByteBuffer.wrap(encoded.payload()).order(ByteOrder.LITTLE_ENDIAN);
        assertThat(encoded.payload()[0]).isEqualTo((byte) 0xC3);
        assertThat(encoded.payload()[1]).isEqualTo((byte) 0x01);
        assertThat(header.getLong(2)).isEqualTo(SchemaNormalization.parsingFingerprint64(CURRENT));
        assertThat(encoded.metadata()).containsEntry(AvroFormat.ENCODING_HEADER, AvroFormat.SINGLE_OBJECT_ENCODING);
    }

    @Test
    void readsAMessageWhoseAttributeWasDropped() {
        format.registerReaderSchema(Order.class, CURRENT);
        var encoded = format.encode(new EncodeContext("orders", new Order("a", 7, "USD"), Wire.snsSqs()));

        assertThat(decode(encoded.payload(), Map.of(), Wire.snsSqs())).isEqualTo(new Order("a", 7, "USD"));
    }

    @Test
    void appliesTheDefaultOfTheReaderSchemaToAMessageWrittenBeforeAFieldExisted() {
        format.registerReaderSchema(Order.class, CURRENT);
        format.registerWriterSchema(BEFORE_CURRENCY);

        var decoded = decode(singleObject(BEFORE_CURRENCY, "a", 7L), Map.of(), Wire.pubSub());

        assertThat(decoded).isEqualTo(new Order("a", 7, "EUR"));
    }

    @Test
    void promotesTypesOfAMessageWrittenWithANarrowerSchema() {
        format.registerReaderSchema(Order.class, CURRENT);
        format.registerWriterSchema(INT_AMOUNT);

        var decoded = decode(singleObject(INT_AMOUNT, "a", 7, "USD"), Map.of(), Wire.snsSqs());

        assertThat(decoded).isEqualTo(new Order("a", 7, "USD"));
    }

    @Test
    void followsAliasesOfAMessageWrittenUnderAnOldFieldName() {
        format.registerReaderSchema(Order.class, ALIASED);
        format.registerWriterSchema(RENAMED_FIELD);

        var decoded = decode(singleObject(RENAMED_FIELD, "a", 9L, "USD"), Map.of(), Wire.pubSub());

        assertThat(decoded).isEqualTo(new Order("a", 9, "USD"));
    }

    @Test
    void namesTheFingerprintOfAnUnknownWriterSchema() {
        format.registerReaderSchema(Order.class, CURRENT);
        var payload = singleObject(BEFORE_CURRENCY, "a", 7L);
        var fingerprint = SchemaNormalization.parsingFingerprint64(BEFORE_CURRENCY);
        var metadata = Map.of(AvroFormat.ENCODING_HEADER, AvroFormat.SINGLE_OBJECT_ENCODING);

        assertThatThrownBy(() -> decode(payload, metadata, Wire.pubSub()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(Long.toString(fingerprint))
                .hasMessageContaining("registerWriterSchema");
    }

    @Test
    void stillReadsABareDatumPublishedBeforeSingleObjectEncoding() {
        format.registerReaderSchema(Order.class, CURRENT);
        var bare = bareDatum(CURRENT, "a", 7L, "USD");

        assertThat(decode(bare, Map.of(), Wire.pubSub())).isEqualTo(new Order("a", 7, "USD"));
    }

    @Test
    void keepsStateBare() {
        format.registerReaderSchema(Order.class, CURRENT);

        var encoded = format.encode(new EncodeContext("orders", new Order("a", 7, "USD"), Wire.state()));

        assertThat(encoded.metadata()).isEmpty();
        assertThat(encoded.payload()).isEqualTo(bareDatum(CURRENT, "a", 7L, "USD"));
    }

    private Object decode(byte[] payload, Map<String, String> metadata, Wire wire) {
        return format.decode(new DecodeContext("orders", payload, metadata, Optional.empty(),
                Target.of(Order.class), wire));
    }

    private static byte[] singleObject(Schema writer, Object... values) {
        var datum = bareDatum(writer, values);
        return ByteBuffer.allocate(10 + datum.length).order(ByteOrder.LITTLE_ENDIAN)
                .put((byte) 0xC3).put((byte) 0x01)
                .putLong(SchemaNormalization.parsingFingerprint64(writer))
                .put(datum).array();
    }

    private static byte[] bareDatum(Schema writer, Object... values) {
        var record = new GenericData.Record(writer);
        for (var i = 0; i < values.length; i++) {
            record.put(i, values[i]);
        }
        try {
            var output = new ByteArrayOutputStream();
            var encoder = EncoderFactory.get().binaryEncoder(output, null);
            new GenericDatumWriter<GenericRecord>(writer).write(record, encoder);
            encoder.flush();
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
